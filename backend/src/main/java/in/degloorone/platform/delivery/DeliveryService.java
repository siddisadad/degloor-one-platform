package in.degloorone.platform.delivery;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.degloorone.platform.business.BusinessService;
import in.degloorone.platform.marketplace.MarketplaceService;
import in.degloorone.platform.notifications.NotificationService;
import in.degloorone.platform.delivery.DeliveryController.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.web.server.ResponseStatusException;

@Service
public class DeliveryService {
    private final JdbcTemplate db;private final ObjectMapper json;private final MarketplaceService market;private final NotificationService notifications;
    public DeliveryService(JdbcTemplate db,ObjectMapper json,MarketplaceService market,NotificationService notifications){this.db=db;this.json=json;this.market=market;this.notifications=notifications;}
    public record Partner(UUID userId,String displayName,UUID cityId,String cityName,String phone,String vehicle,String status,boolean available,String reviewNote){}
    public record Summary(UUID id,UUID orderId,String businessName,String zoneName,String status,UUID partnerId,String partnerName,String orderStatus,String paymentMethod,String paymentStatus,BigDecimal total,OffsetDateTime createdAt){}
    public record History(String event,OffsetDateTime at){}
    public record Detail(Summary summary,JsonNode deliveryAddress,String pickupAddress,List<History> history){}
    private record Locked(UUID orderId,UUID customerId,UUID businessOwner,UUID cityId,String status,UUID partnerId,String orderStatus,String paymentMethod,String paymentStatus){}
    private static final String PARTNER_SQL="SELECT d.*,u.display_name,c.name AS city_name FROM delivery_partners d JOIN users u ON u.id=d.user_id JOIN cities c ON c.id=d.city_id ";
    private static final RowMapper<Partner> PARTNER=(r,n)->new Partner(r.getObject("user_id",UUID.class),r.getString("display_name"),r.getObject("city_id",UUID.class),r.getString("city_name"),r.getString("phone"),r.getString("vehicle"),r.getString("status"),r.getBoolean("available"),r.getString("review_note"));
    private static final String SUMMARY_SQL="SELECT d.*,o.business_name,o.status AS order_status,o.total,p.method AS payment_method,p.status AS payment_status,u.display_name AS partner_name FROM deliveries d JOIN orders o ON o.id=d.order_id JOIN payments p ON p.order_id=o.id LEFT JOIN users u ON u.id=d.partner_id ";
    private static final RowMapper<Summary> SUMMARY=(r,n)->new Summary(r.getObject("id",UUID.class),r.getObject("order_id",UUID.class),r.getString("business_name"),r.getString("zone_name"),r.getString("status"),r.getObject("partner_id",UUID.class),r.getString("partner_name"),r.getString("order_status"),r.getString("payment_method"),r.getString("payment_status"),r.getBigDecimal("total"),in.degloorone.platform.config.MysqlJdbcConfig.utc(r,"created_at"));
    private static ResponseStatusException missing(){return new ResponseStatusException(HttpStatus.NOT_FOUND,"Delivery or partner not found");}
    private static ResponseStatusException conflict(String msg){return new ResponseStatusException(HttpStatus.CONFLICT,msg);}
    private static ResponseStatusException denied(){return new ResponseStatusException(HttpStatus.FORBIDDEN,"Approved delivery partner required");}
    private void audit(UUID actor,String action,UUID id,String details){db.update("INSERT INTO audit_logs(id,actor_id,action,entity_id,details) VALUES (?,?,?,?,?)",UUID.randomUUID(),actor,action,id,details);}
    public Partner profile(UUID user){return db.query(PARTNER_SQL+"WHERE d.user_id=?",PARTNER,user).stream().findFirst().orElseThrow(DeliveryService::missing);}
    @Transactional public Partner submit(UUID user,PartnerInput input){
        db.queryForObject("SELECT id FROM users WHERE id=? AND active FOR UPDATE",UUID.class,user);
        if(!Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM cities WHERE id=?)",Boolean.class,input.cityId())))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Unknown city");
        var existing=db.queryForList("SELECT status FROM delivery_partners WHERE user_id=? FOR UPDATE",String.class,user);
        if(existing.isEmpty())db.update("INSERT INTO delivery_partners(user_id,city_id,phone,vehicle,status) VALUES (?,?,?,?,'PENDING')",user,input.cityId(),input.phone(),input.vehicle().strip());
        else{
            if(!Set.of("PENDING","REJECTED").contains(existing.getFirst()))throw conflict("Approved profile requires an administrative review to change");
            db.update("UPDATE delivery_partners SET city_id=?,phone=?,vehicle=?,status='PENDING',available=false,review_note=NULL,updated_at=now() WHERE user_id=?",input.cityId(),input.phone(),input.vehicle().strip(),user);
        }
        return profile(user);
    }
    @Transactional public Partner review(UUID actor,UUID id,Review body){
        if(actor.equals(id))throw conflict("Administrator cannot verify their own profile");
        if(db.query("SELECT id FROM users WHERE id=? AND active FOR UPDATE",(r,n)->r.getObject(1,UUID.class),id).isEmpty())throw missing();
        if(body.decision()==ReviewDecision.REJECTED&&(body.note()==null||body.note().isBlank()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Rejection requires a note");
        if(db.update("UPDATE delivery_partners SET status=?,available=false,review_note=?,updated_at=now() WHERE user_id=? AND status='PENDING'",body.decision().name(),body.note(),id)!=1)throw conflict("Profile is not pending review");
        if(body.decision()==ReviewDecision.APPROVED)db.update("INSERT INTO user_roles(user_id,role_name) VALUES (?,'DELIVERY_PARTNER') ON DUPLICATE KEY UPDATE user_id=user_id",id);
        audit(actor,"DELIVERY_PARTNER_VERIFICATION",id,body.decision().name());notifications.emit(id,"delivery-verification:"+UUID.randomUUID(),"DELIVERY_VERIFICATION","Delivery profile reviewed","Your delivery partner application was reviewed.","DELIVERY_PARTNER",id);return profile(id);
    }
    @Transactional public Partner available(UUID user,boolean available){
        if(db.update("UPDATE delivery_partners SET available=?,updated_at=now() WHERE user_id=? AND status='APPROVED'",available,user)!=1)throw denied();
        return profile(user);
    }
    public List<Partner> partners(String status,int page,int size){
        if(!Set.of("","PENDING","APPROVED","REJECTED").contains(status))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Unknown partner status");
        return db.query(PARTNER_SQL+"WHERE (?='' OR d.status=?) ORDER BY d.updated_at DESC,d.user_id LIMIT ? OFFSET ?",PARTNER,status,status,size,BusinessService.offset(page,size));
    }
    private Locked lock(UUID id){
        // One lock order across payment, cancellation and dispatch: order first, then delivery, then partner.
        UUID order=db.query("SELECT order_id FROM deliveries WHERE id=?",(r,n)->r.getObject(1,UUID.class),id).stream().findFirst().orElseThrow(DeliveryService::missing);
        db.queryForObject("SELECT id FROM orders WHERE id=? FOR UPDATE",UUID.class,order);
        return readLocked(id,true);
    }
    private Locked readLocked(UUID id,boolean lock){
        return db.query("SELECT d.order_id,o.customer_id,b.owner_id,b.city_id,d.status,d.partner_id,o.status AS order_status,p.method,p.status AS pay_status FROM deliveries d JOIN orders o ON o.id=d.order_id JOIN businesses b ON b.id=o.business_id JOIN payments p ON p.order_id=o.id WHERE d.id=?"+(lock?" FOR UPDATE OF d":""),
            (r,n)->new Locked(r.getObject(1,UUID.class),r.getObject(2,UUID.class),r.getObject(3,UUID.class),r.getObject(4,UUID.class),r.getString(5),r.getObject(6,UUID.class),r.getString(7),r.getString(8),r.getString(9)),id).stream().findFirst().orElseThrow(DeliveryService::missing);
    }
    private static boolean paidOrCash(Locked d){return !d.paymentMethod().equals("UPI_SANDBOX")||d.paymentStatus().equals("SUCCESS");}
    @Transactional public Detail assign(UUID admin,UUID id,UUID partner){
        Locked d=lock(id);
        if(d.status().equals("ASSIGNED")&&Objects.equals(d.partnerId(),partner))return view(id,false);
        if(!d.status().equals("CREATED")||!Set.of("ACCEPTED","PREPARING","READY").contains(d.orderStatus())||!paidOrCash(d))throw conflict("Delivery is not ready for assignment");
        var p=db.query("SELECT d.user_id FROM delivery_partners d JOIN users u ON u.id=d.user_id WHERE d.user_id=? AND d.city_id=? AND d.status='APPROVED' AND d.available AND u.active FOR UPDATE OF d",(r,n)->r.getObject(1,UUID.class),partner,d.cityId());
        if(p.isEmpty())throw conflict("Partner must be verified, available and in the business city");
        if(Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM deliveries WHERE partner_id=? AND status IN ('ASSIGNED','ACCEPTED','PICKED_UP','IN_TRANSIT'))",Boolean.class,partner)))throw conflict("Partner already has an active assignment");
        db.update("UPDATE deliveries SET status='ASSIGNED',partner_id=?,updated_at=now() WHERE id=?",partner,id);
        history(id,admin,"ASSIGNED",partner);audit(admin,"DELIVERY_ASSIGN",id,"Assigned partner "+partner);return view(id,false);
    }
    @Transactional public Detail decide(UUID user,UUID id,boolean accept){
        Locked d=lock(id);requireAssigned(user,d);
        if(accept&&d.status().equals("ACCEPTED"))return view(id,true);
        if(!d.status().equals("ASSIGNED"))throw conflict("Assignment is no longer awaiting a decision");
        db.update("UPDATE deliveries SET status=?,partner_id=?,updated_at=now() WHERE id=?",accept?"ACCEPTED":"CREATED",accept?user:null,id);
        history(id,user,accept?"ACCEPTED":"DECLINED",user);
        return view(id,accept);
    }
    private void requireAssigned(UUID user,Locked d){if(!Objects.equals(d.partnerId(),user))throw missing();if(!profile(user).status().equals("APPROVED"))throw denied();}
    @Transactional public Detail progress(UUID user,UUID id,Update input){
        Locked d=lock(id);requireAssigned(user,d);String next=input.status().name();
        boolean cashRequired=next.equals("DELIVERED")&&!d.paymentMethod().equals("UPI_SANDBOX");
        if(input.cashCollected()!=cashRequired)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Cash confirmation is required only for a cash delivery completion");
        if(d.status().equals(next))return view(id,Set.of("PICKED_UP","IN_TRANSIT").contains(next));
        boolean valid=switch(next){case "PICKED_UP" -> d.status().equals("ACCEPTED")&&d.orderStatus().equals("READY");case "IN_TRANSIT" -> d.status().equals("PICKED_UP")&&d.orderStatus().equals("OUT_FOR_DELIVERY");case "DELIVERED" -> d.status().equals("IN_TRANSIT")&&d.orderStatus().equals("OUT_FOR_DELIVERY");default -> false;};
        if(!valid||!paidOrCash(d))throw conflict("Delivery status transition is not allowed");
        if(next.equals("PICKED_UP"))market.platformProgress(user,d.orderId(),false,false);
        if(next.equals("DELIVERED"))market.platformProgress(user,d.orderId(),true,input.cashCollected());
        db.update("UPDATE deliveries SET status=?,updated_at=now() WHERE id=?",next,id);
        history(id,user,next,user);return view(id,!next.equals("DELIVERED"));
    }
    public List<Summary> adminList(String status,int page,int size){
        if(!Set.of("","CREATED","ASSIGNED","ACCEPTED","PICKED_UP","IN_TRANSIT","DELIVERED","CANCELLED").contains(status))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Unknown delivery status");
        return db.query(SUMMARY_SQL+"WHERE (?='' OR d.status=?) ORDER BY d.created_at DESC,d.id LIMIT ? OFFSET ?",SUMMARY,status,status,size,BusinessService.offset(page,size));
    }
    public List<Summary> assignments(UUID user,int page,int size){if(!profile(user).status().equals("APPROVED"))throw denied();return db.query(SUMMARY_SQL+"WHERE d.partner_id=? ORDER BY d.updated_at DESC,d.id LIMIT ? OFFSET ?",SUMMARY,user,size,BusinessService.offset(page,size));}
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ) public Detail detail(UUID user,UUID id){
        Locked d=readLocked(id,false);
        boolean orderParty=d.customerId().equals(user)||d.businessOwner().equals(user),partner=Objects.equals(d.partnerId(),user),admin=Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM user_roles WHERE user_id=? AND role_name IN ('ADMIN','SUPER_ADMIN'))",Boolean.class,user));
        if(!orderParty&&!partner&&!admin)throw missing();
        if(partner&&!orderParty&&!admin&&!profile(user).status().equals("APPROVED"))throw denied();
        return view(id,orderParty||(partner&&Set.of("ACCEPTED","PICKED_UP","IN_TRANSIT").contains(d.status())));
    }
    private Detail view(UUID id,boolean address){
        Summary summary=db.query(SUMMARY_SQL+"WHERE d.id=?",SUMMARY,id).stream().findFirst().orElseThrow(DeliveryService::missing);
        JsonNode snapshot=null;String pickup=null;
        if(address){
            try{String raw=db.queryForObject("SELECT address_snapshot FROM orders WHERE id=?",String.class,summary.orderId());if(raw!=null)snapshot=json.readTree(raw);}
            catch(Exception e){throw new IllegalStateException("Invalid delivery snapshot",e);}
            pickup=db.queryForObject("SELECT b.address FROM businesses b JOIN orders o ON o.business_id=b.id WHERE o.id=?",String.class,summary.orderId());
        }
        return new Detail(summary,snapshot,pickup,db.query("SELECT event,created_at FROM delivery_status_history WHERE delivery_id=? ORDER BY created_at,id",(r,n)->new History(r.getString(1),in.degloorone.platform.config.MysqlJdbcConfig.utc(r,2)),id));
    }
    private void history(UUID id,UUID actor,String event,UUID partner){UUID key=UUID.randomUUID();db.update("INSERT INTO delivery_status_history(id,delivery_id,actor_id,event,partner_id) VALUES (?,?,?,?,?)",key,id,actor,event,partner);notifications.delivery(id,key,event,partner);}
}
