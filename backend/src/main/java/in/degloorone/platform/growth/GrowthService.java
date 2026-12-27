package in.degloorone.platform.growth;

import in.degloorone.platform.business.BusinessService;
import in.degloorone.platform.growth.GrowthController.*;
import java.math.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class GrowthService {
    private final JdbcTemplate db;
    public GrowthService(JdbcTemplate db){this.db=db;}
    public record Offer(UUID id,UUID businessId,String businessName,UUID cityId,String title,String description,String discountType,BigDecimal discountValue,
        BigDecimal minimumSubtotal,OffsetDateTime startsAt,OffsetDateTime endsAt,String status){}
    public record AppliedOffer(UUID id,String title,BigDecimal discount){}
    public record Feature(UUID id,UUID businessId,String businessName,UUID productId,String productName,String variantLabel,BigDecimal price,Boolean inStock,
        UUID cityId,String cityName,OffsetDateTime startsAt,OffsetDateTime endsAt,boolean active){}
    public record Plan(String code,String name,String description,BigDecimal monthlyPrice,boolean active){}
    public record PlanAssignment(String planCode,String planName,BigDecimal monthlyPrice,LocalDate startsOn,LocalDate endsOn){}
    public record Subscription(String effectivePlanCode,String effectivePlanName,PlanAssignment assignment){}
    public record BusinessRef(UUID id,String name,String cityName){}
    private static final String OFFER_SQL="SELECT o.*,b.name business_name,b.city_id FROM offers o JOIN businesses b ON b.id=o.business_id JOIN users u ON u.id=b.owner_id ";
    private static final String LIVE_OFFER="o.status='ACTIVE' AND b.status='APPROVED' AND u.active AND o.starts_at<=CURRENT_TIMESTAMP(6) AND o.ends_at>CURRENT_TIMESTAMP(6)";
    private static final RowMapper<Offer> OFFER=(r,n)->new Offer(r.getObject("id",UUID.class),r.getObject("business_id",UUID.class),r.getString("business_name"),r.getObject("city_id",UUID.class),r.getString("title"),r.getString("description"),r.getString("discount_type"),r.getBigDecimal("discount_value"),r.getBigDecimal("minimum_subtotal"),in.degloorone.platform.config.MysqlJdbcConfig.utc(r,"starts_at"),in.degloorone.platform.config.MysqlJdbcConfig.utc(r,"ends_at"),r.getString("status"));
    private static final String FEATURE_SQL="SELECT f.*,b.name business_name,b.city_id,c.name city_name,p.name product_name,p.variant_label,p.price,p.in_stock FROM featured_placements f JOIN businesses b ON b.id=f.business_id JOIN cities c ON c.id=b.city_id JOIN users u ON u.id=b.owner_id LEFT JOIN products p ON p.id=f.product_id ";
    private static final RowMapper<Feature> FEATURE=(r,n)->new Feature(r.getObject("id",UUID.class),r.getObject("business_id",UUID.class),r.getString("business_name"),r.getObject("product_id",UUID.class),r.getString("product_name"),r.getString("variant_label"),r.getBigDecimal("price"),(Boolean)r.getObject("in_stock"),r.getObject("city_id",UUID.class),r.getString("city_name"),in.degloorone.platform.config.MysqlJdbcConfig.utc(r,"starts_at"),in.degloorone.platform.config.MysqlJdbcConfig.utc(r,"ends_at"),r.getBoolean("active"));
    private static final RowMapper<Plan> PLAN=(r,n)->new Plan(r.getString("code"),r.getString("name"),r.getString("description"),r.getBigDecimal("monthly_price"),r.getBoolean("active"));
    private static final ZoneId IST=ZoneId.of("Asia/Kolkata");
    private static ResponseStatusException bad(String message){return new ResponseStatusException(HttpStatus.BAD_REQUEST,message);}
    private static ResponseStatusException conflict(String message){return new ResponseStatusException(HttpStatus.CONFLICT,message);}
    private static ResponseStatusException missing(){return new ResponseStatusException(HttpStatus.NOT_FOUND,"Growth record not found");}
    private static ResponseStatusException forbidden(){return new ResponseStatusException(HttpStatus.FORBIDDEN,"Approved business ownership required");}
    static String text(String s){return Objects.requireNonNullElse(s,"").strip();}
    private void lockActor(UUID actor){db.queryForObject("SELECT id FROM users WHERE id=? AND active FOR SHARE",UUID.class,actor);}
    private void audit(UUID actor,String action,UUID entity,String details){db.update("INSERT INTO audit_logs(id,actor_id,action,entity_id,details) VALUES (?,?,?,?,?)",UUID.randomUUID(),actor,action,entity,details);}
    void requireOwner(UUID user,UUID business){if(!Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM businesses WHERE id=? AND owner_id=? AND status='APPROVED')",Boolean.class,business,user)))throw forbidden();}
    private void lockBusiness(UUID business,UUID user){
        if(db.query("SELECT id FROM businesses WHERE id=? AND status='APPROVED' AND (? IS NULL OR owner_id=?) FOR UPDATE",(r,n)->r.getObject(1,UUID.class),business,user,user).isEmpty())throw user==null?missing():forbidden();
    }
    // Called within checkout after its inventory locks. Offer writes take the same business row exclusively.
    public void lockCheckout(UUID business){
        if(db.query("SELECT id FROM businesses WHERE id=? AND status='APPROVED' FOR SHARE",(r,n)->r.getObject(1,UUID.class),business).isEmpty())throw conflict("Business is no longer available");
    }
    private static void window(OffsetDateTime start,OffsetDateTime end){
        OffsetDateTime now=OffsetDateTime.now();
        if(start.isBefore(now.minusDays(1))||start.isAfter(now.plusDays(180))||!end.isAfter(now)||!end.isAfter(start)||end.isAfter(start.plusDays(90)))
            throw bad("Schedule must end in the future, last at most 90 days and start within 180 days");
    }
    public List<Offer> publicOffers(UUID city,UUID business,int page,int size){return db.query(OFFER_SQL+"WHERE "+LIVE_OFFER+" AND (? IS NULL OR b.city_id=?) AND (? IS NULL OR b.id=?) ORDER BY o.ends_at,o.id LIMIT ? OFFSET ?",OFFER,city,city,business,business,size,BusinessService.offset(page,size));}
    public List<Offer> ownOffers(UUID user,UUID id,int page,int size){requireOwner(user,id);return db.query(OFFER_SQL+"WHERE o.business_id=? ORDER BY o.created_at DESC,o.id LIMIT ? OFFSET ?",OFFER,id,size,BusinessService.offset(page,size));}
    public List<Offer> adminOffers(OfferState status,int page,int size){String s=status==null?"":status.name();return db.query(OFFER_SQL+"WHERE (?='' OR o.status=?) ORDER BY o.created_at DESC,o.id LIMIT ? OFFSET ?",OFFER,s,s,size,BusinessService.offset(page,size));}
    private Offer offer(UUID id){return db.query(OFFER_SQL+"WHERE o.id=?",OFFER,id).stream().findFirst().orElseThrow(GrowthService::missing);}
    @Transactional public Offer createOffer(UUID user,UUID business,OfferInput b){
        lockActor(user);lockBusiness(business,user);window(b.startsAt(),b.endsAt());
        if(b.discountType()==DiscountType.PERCENT&&b.discountValue().compareTo(new BigDecimal("90"))>0)throw bad("Percentage discount must be at most 90%");
        if(b.discountType()==DiscountType.FIXED&&b.discountValue().compareTo(b.minimumSubtotal())>=0)throw bad("Fixed discount must be below the minimum basket value");
        if(db.queryForObject("SELECT count(*) FROM offers WHERE business_id=? AND status<>'REMOVED' AND ends_at>UTC_TIMESTAMP(6)",Long.class,business)>=50)throw conflict("At most 50 unexpired offers per business");
        UUID id=UUID.randomUUID();
        db.update("INSERT INTO offers(id,business_id,title,description,discount_type,discount_value,minimum_subtotal,starts_at,ends_at) VALUES (?,?,?,?,?,?,?,?,?)",id,business,text(b.title()),text(b.description()),b.discountType().name(),b.discountValue(),b.minimumSubtotal(),b.startsAt(),b.endsAt());
        audit(user,"OFFER_CREATE",id,"Created scheduled offer");return offer(id);
    }
    @Transactional public Offer changeOffer(UUID user,UUID business,UUID id,OfferState status){
        lockActor(user);lockBusiness(business,user);Offer old=offer(id);if(!business.equals(old.businessId()))throw missing();
        if(status==OfferState.REMOVED||old.status().equals("REMOVED"))throw conflict("Removed offers cannot be changed by the business");
        if(old.status().equals(status.name()))return old;
        if(status==OfferState.ACTIVE&&!old.endsAt().isAfter(OffsetDateTime.now()))throw conflict("Expired offers cannot be resumed");
        db.update("UPDATE offers SET status=?,updated_at=now() WHERE id=?",status.name(),id);audit(user,"OFFER_STATUS",id,status.name());return offer(id);
    }
    @Transactional public Offer removeOffer(UUID actor,UUID id,String note){
        lockActor(actor);Offer old=offer(id);lockBusiness(old.businessId(),null);old=offer(id);
        if(old.status().equals("REMOVED"))return old;
        db.update("UPDATE offers SET status='REMOVED',updated_at=now() WHERE id=?",id);audit(actor,"OFFER_REMOVE",id,text(note));return offer(id);
    }
    static BigDecimal discount(DiscountType type,BigDecimal value,BigDecimal subtotal){
        if(subtotal.signum()<=0)return BigDecimal.ZERO.setScale(2);
        BigDecimal raw=type==DiscountType.PERCENT?subtotal.multiply(value).movePointLeft(2):value;
        return raw.setScale(2,RoundingMode.HALF_UP).min(subtotal.subtract(new BigDecimal("0.01"))).max(BigDecimal.ZERO.setScale(2));
    }
    public AppliedOffer bestOffer(UUID business,BigDecimal subtotal){
        return db.query(OFFER_SQL+"WHERE "+LIVE_OFFER+" AND b.id=? AND o.minimum_subtotal<=? ORDER BY o.id",OFFER,business,subtotal).stream()
            .map(o->new AppliedOffer(o.id(),o.title(),discount(DiscountType.valueOf(o.discountType()),o.discountValue(),subtotal)))
            .filter(o->o.discount().signum()>0).sorted(Comparator.comparing(AppliedOffer::discount).reversed().thenComparing(AppliedOffer::id)).findFirst().orElse(null);
    }
    public List<Feature> publicFeatures(UUID city,int page,int size){return db.query(FEATURE_SQL+"WHERE f.active AND f.starts_at<=CURRENT_TIMESTAMP(6) AND f.ends_at>CURRENT_TIMESTAMP(6) AND b.status='APPROVED' AND u.active AND (f.product_id IS NULL OR (p.published AND p.business_id=b.id)) AND (? IS NULL OR b.city_id=?) ORDER BY f.ends_at,f.id LIMIT ? OFFSET ?",FEATURE,city,city,size,BusinessService.offset(page,size));}
    public List<Feature> features(int page,int size){return db.query(FEATURE_SQL+"ORDER BY f.updated_at DESC,f.id LIMIT ? OFFSET ?",FEATURE,size,BusinessService.offset(page,size));}
    private Feature feature(UUID id){return db.query(FEATURE_SQL+"WHERE f.id=?",FEATURE,id).stream().findFirst().orElseThrow(GrowthService::missing);}
    private void validateTarget(UUID business,UUID product){
        if(product!=null&&!Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM products WHERE id=? AND business_id=? AND published)",Boolean.class,product,business)))throw bad("Choose a published product of the selected business");
    }
    @Transactional public Feature saveFeature(UUID actor,FeatureInput b){
        lockActor(actor);lockBusiness(b.businessId(),null);validateTarget(b.businessId(),b.productId());window(b.startsAt(),b.endsAt());
        var existing=db.query("SELECT id FROM featured_placements WHERE business_id=? AND product_id <=> ? FOR UPDATE",(r,n)->r.getObject(1,UUID.class),b.businessId(),b.productId());
        UUID id=existing.isEmpty()?UUID.randomUUID():existing.getFirst();
        if(existing.isEmpty())db.update("INSERT INTO featured_placements(id,business_id,product_id,starts_at,ends_at) VALUES (?,?,?,?,?)",id,b.businessId(),b.productId(),b.startsAt(),b.endsAt());
        else db.update("UPDATE featured_placements SET starts_at=?,ends_at=?,active=true,updated_at=now() WHERE id=?",b.startsAt(),b.endsAt(),id);
        audit(actor,"FEATURE_SAVE",id,"Scheduled labelled placement");return feature(id);
    }
    @Transactional public Feature featureStatus(UUID actor,UUID id,boolean active){
        lockActor(actor);Feature f=feature(id);lockBusiness(f.businessId(),null);f=feature(id);
        if(f.active()==active)return f;
        if(active){validateTarget(f.businessId(),f.productId());if(!f.endsAt().isAfter(OffsetDateTime.now()))throw conflict("Expired placement cannot be activated");}
        db.update("UPDATE featured_placements SET active=?,updated_at=now() WHERE id=?",active,id);audit(actor,"FEATURE_STATUS",id,active?"ACTIVE":"PAUSED");return feature(id);
    }
    public List<Plan> plans(boolean all){return db.query("SELECT * FROM subscription_plans WHERE (? OR active) ORDER BY CASE WHEN code='FREE' THEN 0 ELSE 1 END,code",PLAN,all);}
    @Transactional public Plan savePlan(UUID actor,String code,PlanInput b){
        lockActor(actor);if(!code.matches("[A-Z][A-Z0-9_]{0,29}"))throw bad("Invalid plan code");
        if(code.equals("FREE")&&(!b.active()||b.monthlyPrice()==null||b.monthlyPrice().signum()!=0))throw bad("Free base plan must remain active and zero-priced");
        db.update("INSERT INTO subscription_plans(code,name,description,monthly_price,active) VALUES (?,?,?,?,?) ON DUPLICATE KEY UPDATE name=VALUES(name),description=VALUES(description),monthly_price=VALUES(monthly_price),active=VALUES(active),updated_at=now()",code,text(b.name()),text(b.description()),b.monthlyPrice(),b.active());
        audit(actor,"PLAN_SAVE",UUID.nameUUIDFromBytes(code.getBytes(StandardCharsets.UTF_8)),"Plan "+code+" metadata updated");return db.queryForObject("SELECT * FROM subscription_plans WHERE code=?",PLAN,code);
    }
    public Subscription subscription(UUID user,UUID id){requireOwner(user,id);return adminSubscription(id);}
    public Subscription adminSubscription(UUID id){
        if(!Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM businesses WHERE id=? AND status='APPROVED')",Boolean.class,id)))throw missing();
        PlanAssignment assignment=db.query("SELECT * FROM business_subscriptions WHERE business_id=?",(r,n)->new PlanAssignment(r.getString("plan_code"),r.getString("plan_name"),r.getBigDecimal("monthly_price"),r.getObject("starts_on",LocalDate.class),r.getObject("ends_on",LocalDate.class)),id).stream().findFirst().orElse(null);
        LocalDate today=LocalDate.now(IST);
        boolean current=assignment!=null&&!today.isBefore(assignment.startsOn())&&!today.isAfter(assignment.endsOn());
        return new Subscription(current?assignment.planCode():"FREE",current?assignment.planName():db.queryForObject("SELECT name FROM subscription_plans WHERE code='FREE'",String.class),assignment);
    }
    @Transactional public Subscription assign(UUID actor,UUID id,Assignment b){
        lockActor(actor);lockBusiness(id,null);LocalDate today=LocalDate.now(IST);
        if(b.startsOn().isBefore(today)||b.startsOn().isAfter(today.plusDays(90))||b.endsOn().isBefore(b.startsOn())||b.endsOn().isAfter(b.startsOn().plusDays(365)))throw bad("Assignment must start today through 90 days ahead and last at most 366 days");
        Plan plan=db.query("SELECT * FROM subscription_plans WHERE code=? AND active FOR SHARE",PLAN,b.planCode()).stream().findFirst().orElseThrow(()->bad("Choose an active plan"));
        db.update("INSERT INTO business_subscriptions(business_id,plan_code,plan_name,monthly_price,starts_on,ends_on) VALUES (?,?,?,?,?,?) ON DUPLICATE KEY UPDATE plan_code=VALUES(plan_code),plan_name=VALUES(plan_name),monthly_price=VALUES(monthly_price),starts_on=VALUES(starts_on),ends_on=VALUES(ends_on),updated_at=now()",id,plan.code(),plan.name(),plan.monthlyPrice(),b.startsOn(),b.endsOn());
        audit(actor,"SUBSCRIPTION_ASSIGN",id,"Manual plan "+plan.code()+" "+b.startsOn()+"–"+b.endsOn());return adminSubscription(id);
    }
    public List<BusinessRef> businesses(String q,int page,int size){
        if(q.length()>150)throw bad("Search too long");
        return db.query("SELECT b.id,b.name,c.name city_name FROM businesses b JOIN cities c ON c.id=b.city_id WHERE b.status='APPROVED' AND (?='' OR LOCATE(LOWER(?),LOWER(b.name))>0) ORDER BY b.name,b.id LIMIT ? OFFSET ?",(r,n)->new BusinessRef(r.getObject(1,UUID.class),r.getString(2),r.getString(3)),q,q,size,BusinessService.offset(page,size));
    }
}
