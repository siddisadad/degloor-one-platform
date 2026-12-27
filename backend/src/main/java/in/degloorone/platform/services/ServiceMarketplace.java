package in.degloorone.platform.services;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.degloorone.platform.business.BusinessService;
import in.degloorone.platform.notifications.NotificationService;
import in.degloorone.platform.services.ServiceController.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.*;
import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ServiceMarketplace {
    private final JdbcTemplate db;private final ObjectMapper json;private final NotificationService notifications;
    public ServiceMarketplace(JdbcTemplate db,ObjectMapper json,NotificationService notifications){this.db=db;this.json=json;this.notifications=notifications;}
    public record Category(UUID id,String name,String description,boolean active){}
    public record CategoryRef(UUID id,String name,boolean active){}
    public record PublicProvider(UUID id,UUID cityId,String cityName,String name,String area,String description,boolean available,boolean isDemo,List<CategoryRef> categories,BigDecimal averageRating,long reviewCount){}
    public record Profile(UUID id,UUID userId,UUID cityId,String cityName,String name,String area,String phone,String description,String status,boolean available,String reviewNote,List<CategoryRef> categories){}
    public record RequestSummary(UUID id,UUID providerId,String providerName,String categoryName,String customerName,String area,OffsetDateTime scheduledStart,OffsetDateTime scheduledEnd,String status,OffsetDateTime createdAt){}
    public record History(String status,OffsetDateTime at){}
    public record RequestDetail(RequestSummary summary,String details,JsonNode address,List<History> history){}
    private record Locked(UUID customer,UUID provider,UUID providerUser,String providerStatus,Status status,OffsetDateTime start,OffsetDateTime end){}
    private static final RowMapper<Category> CATEGORY=(r,n)->new Category(r.getObject("id",UUID.class),r.getString("name"),r.getString("description"),r.getBoolean("active"));
    private static final String CATEGORY_JSON="(SELECT COALESCE(JSON_ARRAYAGG(JSON_OBJECT('id',c.id,'name',c.name,'active',c.active)),'[]') FROM service_provider_categories pc JOIN service_categories c ON c.id=pc.category_id WHERE pc.provider_id=p.id";
    private static final String PUBLIC_SQL="SELECT p.*,ct.name AS city_name,"+CATEGORY_JSON+" AND c.active) AS category_data,COALESCE(r.average,0) AS average_rating,COALESCE(r.review_count,0) AS review_count FROM service_providers p JOIN cities ct ON ct.id=p.city_id JOIN users u ON u.id=p.user_id LEFT JOIN (SELECT provider_id,ROUND(AVG(rating),1) AS average,COUNT(*) AS review_count FROM reviews WHERE status='PUBLISHED' GROUP BY provider_id) r ON r.provider_id=p.id ";
    private static final String PROFILE_SQL="SELECT p.*,ct.name AS city_name,"+CATEGORY_JSON+") AS category_data FROM service_providers p JOIN cities ct ON ct.id=p.city_id ";
    private static final String PUBLIC_FILTER="p.status='APPROVED' AND (u.active OR p.is_demo) AND EXISTS(SELECT 1 FROM service_provider_categories pc JOIN service_categories c ON c.id=pc.category_id WHERE pc.provider_id=p.id AND c.active)";
    private static final String SUMMARY_SQL="SELECT r.*,r.address_snapshot->>'$.area' AS area FROM service_requests r ";
    private static final RowMapper<RequestSummary> SUMMARY=(r,n)->new RequestSummary(r.getObject("id",UUID.class),r.getObject("provider_id",UUID.class),r.getString("provider_name"),r.getString("category_name"),r.getString("customer_name"),r.getString("area"),in.degloorone.platform.config.MysqlJdbcConfig.utc(r,"scheduled_start"),in.degloorone.platform.config.MysqlJdbcConfig.utc(r,"scheduled_end"),r.getString("status"),in.degloorone.platform.config.MysqlJdbcConfig.utc(r,"created_at"));
    private static ResponseStatusException missing(){return new ResponseStatusException(HttpStatus.NOT_FOUND,"Service provider or request not found");}
    private static ResponseStatusException bad(String msg){return new ResponseStatusException(HttpStatus.BAD_REQUEST,msg);}
    private static ResponseStatusException conflict(String msg){return new ResponseStatusException(HttpStatus.CONFLICT,msg);}
    private static ResponseStatusException denied(){return new ResponseStatusException(HttpStatus.FORBIDDEN,"Approved service provider required");}
    private void lockUser(UUID user){if(db.query("SELECT id FROM users WHERE id=? AND active FOR UPDATE",(r,n)->r.getObject(1,UUID.class),user).isEmpty())throw missing();}
    private void audit(UUID actor,String action,UUID entity,String details){db.update("INSERT INTO audit_logs(id,actor_id,action,entity_id,details) VALUES (?,?,?,?,?)",UUID.randomUUID(),actor,action,entity,details);}
    private List<CategoryRef> refs(ResultSet r)throws SQLException{
        try{return json.readValue(r.getString("category_data"),new TypeReference<List<CategoryRef>>(){});}catch(Exception e){throw new IllegalStateException("Invalid category data",e);}
    }
    private PublicProvider publicRow(ResultSet r,int n)throws SQLException{return new PublicProvider(r.getObject("id",UUID.class),r.getObject("city_id",UUID.class),r.getString("city_name"),r.getString("name"),r.getString("area"),r.getString("description"),r.getBoolean("available"),r.getBoolean("is_demo"),refs(r),r.getBigDecimal("average_rating"),r.getLong("review_count"));}
    private Profile profileRow(ResultSet r,int n)throws SQLException{return new Profile(r.getObject("id",UUID.class),r.getObject("user_id",UUID.class),r.getObject("city_id",UUID.class),r.getString("city_name"),r.getString("name"),r.getString("area"),r.getString("phone"),r.getString("description"),r.getString("status"),r.getBoolean("available"),r.getString("review_note"),refs(r));}
    public List<Category> categories(boolean all){return db.query("SELECT * FROM service_categories WHERE (? OR active) ORDER BY name,id",CATEGORY,all);}
    @Transactional public Category saveCategory(UUID actor,UUID id,CategoryInput b){
        UUID key=id==null?UUID.randomUUID():id;
        try{
            if(id==null)db.update("INSERT INTO service_categories(id,name,description,active) VALUES (?,?,?,?)",key,b.name().strip(),Objects.requireNonNullElse(b.description(),"").strip(),b.active());
            else if(db.update("UPDATE service_categories SET name=?,description=?,active=?,updated_at=now() WHERE id=?",b.name().strip(),Objects.requireNonNullElse(b.description(),"").strip(),b.active(),key)!=1)throw missing();
        }catch(DuplicateKeyException e){throw conflict("Service category name already exists");}
        audit(actor,"SERVICE_CATEGORY_SAVE",key,"Category active: "+b.active());
        return db.queryForObject("SELECT * FROM service_categories WHERE id=?",CATEGORY,key);
    }
    public List<PublicProvider> discover(String q,UUID city,UUID category,String categoryName,boolean availableOnly,double minRating,int page,int size){
        if(q.length()>150||categoryName.length()>80||!Double.isFinite(minRating)||minRating<0||minRating>5)throw bad("Invalid service filters");
        return db.query(PUBLIC_SQL+"WHERE "+PUBLIC_FILTER+" AND (? IS NULL OR p.city_id=?) AND (NOT ? OR p.available) AND COALESCE(r.average,0)>=? AND EXISTS(SELECT 1 FROM service_provider_categories pc JOIN service_categories c ON c.id=pc.category_id WHERE pc.provider_id=p.id AND c.active AND (? IS NULL OR c.id=?) AND (?='' OR lower(c.name)=lower(?)) AND (?='' OR LOCATE(LOWER(?),LOWER(CONCAT(p.name,' ',p.description,' ',p.area,' ',c.name)))>0)) ORDER BY p.available DESC,p.name,p.id LIMIT ? OFFSET ?",
            this::publicRow,city,city,availableOnly,minRating,category,category,categoryName,categoryName,q,q,size,BusinessService.offset(page,size));
    }
    public PublicProvider publicProvider(UUID id){return db.query(PUBLIC_SQL+"WHERE p.id=? AND "+PUBLIC_FILTER,this::publicRow,id).stream().findFirst().orElseThrow(ServiceMarketplace::missing);}
    public Profile profile(UUID user){return db.query(PROFILE_SQL+"WHERE p.user_id=?",this::profileRow,user).stream().findFirst().orElseThrow(ServiceMarketplace::missing);}
    private Profile profileById(UUID id){return db.query(PROFILE_SQL+"WHERE p.id=?",this::profileRow,id).stream().findFirst().orElseThrow(ServiceMarketplace::missing);}
    @Transactional public Profile submit(UUID user,ProfileInput body){
        lockUser(user);
        if(!Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM cities WHERE id=?)",Boolean.class,body.cityId())))throw bad("Unknown city");
        if(new HashSet<>(body.categoryIds()).size()!=body.categoryIds().size())throw bad("Duplicate service categories");
        for(UUID cid:body.categoryIds().stream().sorted().toList()){
            if(db.query("SELECT id FROM service_categories WHERE id=? AND active FOR SHARE",(r,n)->r.getObject(1,UUID.class),cid).isEmpty())throw bad("Choose active service categories");
        }
        var existing=db.queryForList("SELECT status FROM service_providers WHERE user_id=? FOR UPDATE",String.class,user);
        if(existing.isEmpty()){
            db.update("INSERT INTO service_providers(id,user_id,city_id,name,area,phone,description,status) VALUES (?,?,?,?,?,?,?,'PENDING')",
                UUID.randomUUID(),user,body.cityId(),body.name().strip(),body.area().strip(),body.phone(),body.description().strip());
        }else{
            if(!Set.of("PENDING","REJECTED").contains(existing.getFirst()))throw conflict("Approved profile requires administrative review before identity changes");
            db.update("UPDATE service_providers SET city_id=?,name=?,area=?,phone=?,description=?,status='PENDING',available=false,review_note=NULL,updated_at=now() WHERE user_id=?",
                body.cityId(),body.name().strip(),body.area().strip(),body.phone(),body.description().strip(),user);
        }
        UUID id=db.queryForObject("SELECT id FROM service_providers WHERE user_id=?",UUID.class,user);
        db.update("DELETE FROM service_provider_categories WHERE provider_id=?",id);
        for(UUID category:body.categoryIds())db.update("INSERT INTO service_provider_categories(provider_id,category_id) VALUES (?,?)",id,category);
        return profile(user);
    }
    @Transactional public Profile available(UUID user,boolean value){
        if(db.update("UPDATE service_providers SET available=?,updated_at=now() WHERE user_id=? AND status='APPROVED'",value,user)!=1)throw denied();return profile(user);
    }
    public List<Profile> profiles(String status,int page,int size){
        if(!Set.of("","PENDING","APPROVED","REJECTED").contains(status))throw bad("Unknown verification status");
        return db.query(PROFILE_SQL+"WHERE (?='' OR p.status=?) ORDER BY p.updated_at DESC,p.id LIMIT ? OFFSET ?",this::profileRow,status,status,size,BusinessService.offset(page,size));
    }
    @Transactional public Profile verify(UUID actor,UUID id,Verification body){
        Profile p=profileById(id);
        if(actor.equals(p.userId()))throw conflict("Administrator cannot verify their own profile");
        if(body.decision()==Decision.REJECTED&&(body.note()==null||body.note().isBlank()))throw bad("Rejection note required");
        lockUser(p.userId());
        if(db.update("UPDATE service_providers SET status=?,available=false,review_note=?,updated_at=now() WHERE id=? AND status='PENDING'",body.decision().name(),body.note(),id)!=1)throw conflict("Profile is not pending review");
        if(body.decision()==Decision.APPROVED)db.update("INSERT INTO user_roles(user_id,role_name) VALUES (?,'SERVICE_PROVIDER') ON DUPLICATE KEY UPDATE user_id=user_id",p.userId());
        audit(actor,"SERVICE_PROVIDER_VERIFICATION",id,body.decision().name());
        notifications.emit(p.userId(),"service-verification:"+UUID.randomUUID(),"SERVICE_VERIFICATION","Service profile reviewed","Your service provider application was "+body.decision().name().toLowerCase(Locale.ROOT)+".","SERVICE_PROVIDER",id);
        return profileById(id);
    }
    private static String digest(String value){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}}
    @Transactional public RequestDetail request(UUID customer,RequestInput body){
        lockUser(customer);
        String details=body.details().strip();
        String fingerprint=digest(body.providerId()+":"+body.categoryId()+":"+body.addressId()+":"+body.scheduledStart().toInstant()+":"+body.durationMinutes()+":"+details);
        var prior=db.query("SELECT id,request_fingerprint FROM service_requests WHERE customer_id=? AND idempotency_key=?",(r,n)->Map.entry(r.getObject(1,UUID.class),r.getString(2)),customer,body.idempotencyKey());
        if(!prior.isEmpty()){
            if(!prior.getFirst().getValue().equals(fingerprint))throw conflict("Idempotency key used for different booking details");
            return view(prior.getFirst().getKey(),true);
        }
        Instant now=Instant.now(),start=body.scheduledStart().toInstant();
        if(start.isBefore(now.plusSeconds(5*60))||start.isAfter(now.plus(Duration.ofDays(90))))throw bad("Choose a start at least five minutes and no more than 90 days ahead");
        var p=db.query("SELECT p.id,p.user_id,p.name,p.city_id,c.name AS category_name FROM service_providers p JOIN users u ON u.id=p.user_id JOIN service_provider_categories pc ON pc.provider_id=p.id JOIN service_categories c ON c.id=pc.category_id WHERE p.id=? AND c.id=? AND p.status='APPROVED' AND p.available AND NOT p.is_demo AND c.active AND u.active FOR SHARE OF p,c",
          (r,n)->new Object[]{r.getObject("user_id",UUID.class),r.getString("name"),r.getObject("city_id",UUID.class),r.getString("category_name")},body.providerId(),body.categoryId()).stream().findFirst().orElseThrow(()->conflict("Service provider/category is not available"));
        UUID providerUser=(UUID)p[0];
        if(customer.equals(providerUser))throw conflict("You cannot book your own service");
        var addresses=db.query("SELECT JSON_OBJECT('recipientName',recipient_name,'phone',phone,'line1',line1,'line2',line2,'area',area,'postalCode',postal_code,'cityId',city_id) FROM addresses WHERE id=? AND user_id=? AND city_id=?",(r,n)->r.getString(1),body.addressId(),customer,p[2]);
        if(addresses.isEmpty())throw bad("Select your own address in the provider city");
        UUID id=UUID.randomUUID();String customerName=db.queryForObject("SELECT display_name FROM users WHERE id=?",String.class,customer);
        db.update("INSERT INTO service_requests(id,customer_id,provider_id,category_id,category_name,provider_name,customer_name,address_snapshot,details,scheduled_start,scheduled_end,status,idempotency_key,request_fingerprint) VALUES (?,?,?,?,?,?,?,CAST(? AS JSON),?,?,?,'REQUESTED',?,?)",
            id,customer,body.providerId(),body.categoryId(),p[3],p[1],customerName,addresses.getFirst(),details,body.scheduledStart(),body.scheduledStart().plusMinutes(body.durationMinutes()),body.idempotencyKey(),fingerprint);
        history(id,customer,Status.REQUESTED);notice(id,customer,providerUser,Status.REQUESTED);return view(id,true);
    }
    public List<RequestSummary> customerRequests(UUID user,int page,int size){return db.query(SUMMARY_SQL+"WHERE r.customer_id=? ORDER BY created_at DESC,id LIMIT ? OFFSET ?",SUMMARY,user,size,BusinessService.offset(page,size));}
    public List<RequestSummary> providerRequests(UUID user,int page,int size){Profile p=profile(user);if(!p.status().equals("APPROVED"))throw denied();return db.query(SUMMARY_SQL+"WHERE r.provider_id=? ORDER BY created_at DESC,id LIMIT ? OFFSET ?",SUMMARY,p.id(),size,BusinessService.offset(page,size));}
    public List<RequestSummary> adminRequests(String status,int page,int size){
        if(!status.isEmpty())try{Status.valueOf(status);}catch(IllegalArgumentException e){throw bad("Unknown service status");}
        return db.query(SUMMARY_SQL+"WHERE (?='' OR r.status=?) ORDER BY created_at DESC,id LIMIT ? OFFSET ?",SUMMARY,status,status,size,BusinessService.offset(page,size));
    }
    private Locked read(UUID id,boolean lock){
        return db.query("SELECT r.customer_id,r.provider_id,p.user_id,p.status AS provider_status,r.status,r.scheduled_start,r.scheduled_end FROM service_requests r JOIN service_providers p ON p.id=r.provider_id WHERE r.id=?"+(lock?" FOR UPDATE OF r":""),
            (r,n)->new Locked(r.getObject(1,UUID.class),r.getObject(2,UUID.class),r.getObject(3,UUID.class),r.getString(4),Status.valueOf(r.getString(5)),in.degloorone.platform.config.MysqlJdbcConfig.utc(r,6),in.degloorone.platform.config.MysqlJdbcConfig.utc(r,7)),id).stream().findFirst().orElseThrow(ServiceMarketplace::missing);
    }
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ) public RequestDetail detail(UUID user,UUID id){
        Locked r=read(id,false);boolean customer=r.customer().equals(user);
        if(!customer&&!r.providerUser().equals(user))throw missing();
        if(!customer&&!r.providerStatus().equals("APPROVED"))throw denied();return view(id,customer||showsAddress(r.status()));
    }
    private static boolean showsAddress(Status s){return Set.of(Status.ACCEPTED,Status.IN_PROGRESS,Status.AWAITING_CONFIRMATION).contains(s);}
    static boolean allowed(Status from,Status to,boolean customer){
        if(customer)return (from==Status.REQUESTED||from==Status.ACCEPTED)&&to==Status.CANCELLED||from==Status.AWAITING_CONFIRMATION&&to==Status.COMPLETED;
        return switch(from){case REQUESTED -> to==Status.ACCEPTED||to==Status.DECLINED;case ACCEPTED -> to==Status.IN_PROGRESS||to==Status.CANCELLED;case IN_PROGRESS -> to==Status.AWAITING_CONFIRMATION;default -> false;};
    }
    private static boolean actorTarget(Status to,boolean customer){return customer?Set.of(Status.CANCELLED,Status.COMPLETED).contains(to):Set.of(Status.ACCEPTED,Status.DECLINED,Status.IN_PROGRESS,Status.AWAITING_CONFIRMATION,Status.CANCELLED).contains(to);}
    @Transactional public RequestDetail transition(UUID actor,UUID id,Status next){
        // Provider row serializes acceptance across all requests; always lock provider before request.
        UUID provider=db.query("SELECT provider_id FROM service_requests WHERE id=?",(r,n)->r.getObject(1,UUID.class),id).stream().findFirst().orElseThrow(ServiceMarketplace::missing);
        db.queryForObject("SELECT id FROM service_providers WHERE id=? FOR UPDATE",UUID.class,provider);
        Locked r=read(id,true);boolean customer=r.customer().equals(actor);
        if(!customer&&!r.providerUser().equals(actor))throw missing();
        if(!customer&&!r.providerStatus().equals("APPROVED"))throw denied();
        if(!actorTarget(next,customer))throw conflict("Action not permitted for this role");
        if(r.status()==next)return view(id,customer||showsAddress(next));
        if(!allowed(r.status(),next,customer))throw conflict("Service status transition is not allowed");
        if(next==Status.ACCEPTED){
            if(r.start().toInstant().isBefore(Instant.now()))throw conflict("Requested appointment time has passed");
            if(Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM service_requests WHERE provider_id=? AND id<>? AND status IN ('ACCEPTED','IN_PROGRESS','AWAITING_CONFIRMATION') AND scheduled_start<? AND scheduled_end>?)",Boolean.class,r.provider(),id,r.end(),r.start())))throw conflict("Provider already has an overlapping appointment");
        }
        db.update("UPDATE service_requests SET status=?,updated_at=now() WHERE id=?",next.name(),id);
        history(id,actor,next);notice(id,r.customer(),r.providerUser(),next);return view(id,customer||showsAddress(next));
    }
    private RequestDetail view(UUID id,boolean address){
        RequestSummary summary=db.query(SUMMARY_SQL+"WHERE r.id=?",SUMMARY,id).stream().findFirst().orElseThrow(ServiceMarketplace::missing);
        String details=db.queryForObject("SELECT details FROM service_requests WHERE id=?",String.class,id);JsonNode value=null;
        if(address)try{value=json.readTree(db.queryForObject("SELECT address_snapshot FROM service_requests WHERE id=?",String.class,id));}catch(Exception e){throw new IllegalStateException("Invalid saved address",e);}
        return new RequestDetail(summary,details,value,db.query("SELECT status,created_at FROM service_request_history WHERE request_id=? ORDER BY created_at,id",(r,n)->new History(r.getString(1),in.degloorone.platform.config.MysqlJdbcConfig.utc(r,2)),id));
    }
    private void history(UUID id,UUID actor,Status status){db.update("INSERT INTO service_request_history(id,request_id,actor_id,status) VALUES (?,?,?,?)",UUID.randomUUID(),id,actor,status.name());}
    private void notice(UUID id,UUID customer,UUID provider,Status status){
        String key="service:"+id+":"+status,type="SERVICE_"+status,message="Service request status: "+status.name().replace('_',' ').toLowerCase(Locale.ROOT)+".";
        notifications.emit(customer,key,type,"Service request update",message,"SERVICE_REQUEST",id);notifications.emit(provider,key,type,"Service request update",message,"SERVICE_REQUEST",id);
    }
}
