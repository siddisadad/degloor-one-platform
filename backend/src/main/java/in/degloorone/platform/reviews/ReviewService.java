package in.degloorone.platform.reviews;

import in.degloorone.platform.business.BusinessService;
import in.degloorone.platform.notifications.NotificationService;
import in.degloorone.platform.reviews.ReviewController.*;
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
public class ReviewService {
    private final JdbcTemplate db;private final NotificationService notifications;
    public ReviewService(JdbcTemplate db,NotificationService notifications){this.db=db;this.notifications=notifications;}
    public record PublicReview(UUID id,int rating,String comment,OffsetDateTime createdAt){}
    public record PublicReviews(BigDecimal averageRating,long reviewCount,List<PublicReview> items){}
    public record OwnReview(UUID id,UUID orderId,UUID serviceRequestId,int rating,String comment,String status,OffsetDateTime createdAt){}
    public record ReportView(UUID id,String reason,OffsetDateTime createdAt,OffsetDateTime resolvedAt){}
    public record ModerationRow(UUID id,String targetName,int rating,String comment,String status,long openReports,OffsetDateTime createdAt){}
    public record ModerationAction(String decision,String note,OffsetDateTime createdAt){}
    public record ModerationDetail(ModerationRow review,List<ReportView> reports,List<ModerationAction> history){}
    private record Source(UUID customer,UUID target,UUID targetOwner,String status){}
    private static final RowMapper<OwnReview> OWN=(r,n)->new OwnReview(r.getObject("id",UUID.class),r.getObject("order_id",UUID.class),r.getObject("service_request_id",UUID.class),r.getInt("rating"),r.getString("comment"),r.getString("status"),in.degloorone.platform.config.MysqlJdbcConfig.utc(r,"created_at"));
    private static final RowMapper<ReportView> REPORT=(r,n)->new ReportView(r.getObject("id",UUID.class),r.getString("reason"),in.degloorone.platform.config.MysqlJdbcConfig.utc(r,"created_at"),in.degloorone.platform.config.MysqlJdbcConfig.utc(r,"resolved_at"));
    private static final String MOD_SQL="SELECT r.*,COALESCE(b.name,p.name) AS target_name,(SELECT count(*) FROM review_reports rr WHERE rr.review_id=r.id AND rr.resolved_at IS NULL) AS open_reports FROM reviews r LEFT JOIN businesses b ON b.id=r.business_id LEFT JOIN service_providers p ON p.id=r.provider_id ";
    private static final RowMapper<ModerationRow> MOD=(r,n)->new ModerationRow(r.getObject("id",UUID.class),r.getString("target_name"),r.getInt("rating"),r.getString("comment"),r.getString("status"),r.getLong("open_reports"),in.degloorone.platform.config.MysqlJdbcConfig.utc(r,"created_at"));
    private static ResponseStatusException missing(){return new ResponseStatusException(HttpStatus.NOT_FOUND,"Review or eligible request not found");}
    private static ResponseStatusException conflict(String message){return new ResponseStatusException(HttpStatus.CONFLICT,message);}
    private static void one(UUID order,UUID service){if((order==null)==(service==null))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Select exactly one completed order or service");}
    @Transactional public OwnReview create(UUID user,Input body){
        one(body.orderId(),body.serviceRequestId());boolean order=body.orderId()!=null;UUID sourceId=order?body.orderId():body.serviceRequestId();
        // Source must be completed and owned by this actual customer; the review target is server-derived.
        String sql=order?"SELECT o.customer_id,o.business_id,b.owner_id,o.status FROM orders o JOIN businesses b ON b.id=o.business_id WHERE o.id=? FOR UPDATE OF o":
            "SELECT r.customer_id,r.provider_id,p.user_id,r.status FROM service_requests r JOIN service_providers p ON p.id=r.provider_id WHERE r.id=? FOR UPDATE OF r";
        Source source=db.query(sql,(r,n)->new Source(r.getObject(1,UUID.class),r.getObject(2,UUID.class),r.getObject(3,UUID.class),r.getString(4)),sourceId).stream().findFirst().orElseThrow(ReviewService::missing);
        if(!source.customer().equals(user))throw missing();
        if(!source.status().equals("COMPLETED"))throw conflict("Complete the order or service before reviewing");
        if(source.targetOwner().equals(user))throw conflict("You cannot review your own business or service");
        String comment=Objects.requireNonNullElse(body.comment(),"").strip();
        var existing=db.query("SELECT * FROM reviews WHERE "+(order?"order_id":"service_request_id")+"=? AND customer_id=?",OWN,sourceId,user);
        if(!existing.isEmpty()){
            OwnReview r=existing.getFirst();if(r.rating()!=body.rating()||!r.comment().equals(comment))throw conflict("A review already exists for this order or service");return r;
        }
        UUID id=UUID.randomUUID();
        db.update("INSERT INTO reviews(id,customer_id,order_id,service_request_id,business_id,provider_id,rating,comment) VALUES (?,?,?,?,?,?,?,?)",id,user,body.orderId(),body.serviceRequestId(),order?source.target():null,order?null:source.target(),body.rating(),comment);
        notifications.emit(source.targetOwner(),"review:"+id,"REVIEW_CREATED","New verified review","A customer reviewed a completed order or service.","REVIEW",id);
        return db.queryForObject("SELECT * FROM reviews WHERE id=?",OWN,id);
    }
    public OwnReview mine(UUID user,UUID order,UUID service){one(order,service);return db.query("SELECT * FROM reviews WHERE customer_id=? AND "+(order!=null?"order_id":"service_request_id")+"=?",OWN,user,order!=null?order:service).stream().findFirst().orElseThrow(ReviewService::missing);}
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ) public PublicReviews publicReviews(UUID id,boolean provider,int page,int size){
        String check=provider?"SELECT EXISTS(SELECT 1 FROM service_providers p JOIN users u ON u.id=p.user_id WHERE p.id=? AND p.status='APPROVED' AND u.active AND EXISTS(SELECT 1 FROM service_provider_categories pc JOIN service_categories c ON c.id=pc.category_id WHERE pc.provider_id=p.id AND c.active))":"SELECT EXISTS(SELECT 1 FROM businesses WHERE id=? AND status='APPROVED')";
        if(!Boolean.TRUE.equals(db.queryForObject(check,Boolean.class,id)))throw missing();
        String where=" WHERE "+(provider?"provider_id":"business_id")+"=? AND status='PUBLISHED'";
        return db.queryForObject("SELECT COALESCE(round(avg(rating),1),0) AS avg,count(*) FROM reviews"+where,(r,n)->new PublicReviews(r.getBigDecimal(1),r.getLong(2),db.query("SELECT id,rating,comment,created_at FROM reviews"+where+" ORDER BY created_at DESC,id LIMIT ? OFFSET ?",(row,i)->new PublicReview(row.getObject(1,UUID.class),row.getInt(2),row.getString(3),in.degloorone.platform.config.MysqlJdbcConfig.utc(row,4)),id,size,BusinessService.offset(page,size))),id);
    }
    @Transactional public ReportView report(UUID user,UUID id,Report body){
        var row=db.query("SELECT customer_id,status FROM reviews WHERE id=? FOR UPDATE",(r,n)->Map.entry(r.getObject(1,UUID.class),r.getString(2)),id).stream().findFirst().orElseThrow(ReviewService::missing);
        if(!row.getValue().equals("PUBLISHED"))throw missing();
        if(row.getKey().equals(user))throw conflict("You cannot report your own review");
        var prior=db.query("SELECT * FROM review_reports WHERE review_id=? AND reporter_id=?",REPORT,id,user);
        if(!prior.isEmpty()){
            if(!prior.getFirst().reason().equals(body.reason().strip()))throw conflict("You already reported this review");return prior.getFirst();
        }
        UUID report=UUID.randomUUID();db.update("INSERT INTO review_reports(id,review_id,reporter_id,reason) VALUES (?,?,?,?)",report,id,user,body.reason().strip());
        return db.queryForObject("SELECT * FROM review_reports WHERE id=?",REPORT,report);
    }
    public List<ModerationRow> queue(int page,int size){return db.query(MOD_SQL+"WHERE EXISTS(SELECT 1 FROM review_reports rr WHERE rr.review_id=r.id AND rr.resolved_at IS NULL) ORDER BY r.created_at,r.id LIMIT ? OFFSET ?",MOD,size,BusinessService.offset(page,size));}
    public List<ModerationRow> all(String status,int page,int size){
        if(!Set.of("","PUBLISHED","HIDDEN").contains(status))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid review status");
        return db.query(MOD_SQL+"WHERE (?='' OR r.status=?) ORDER BY r.created_at DESC,r.id LIMIT ? OFFSET ?",MOD,status,status,size,BusinessService.offset(page,size));
    }
    public ModerationDetail modDetail(UUID id){
        ModerationRow review=db.query(MOD_SQL+"WHERE r.id=?",MOD,id).stream().findFirst().orElseThrow(ReviewService::missing);
        return new ModerationDetail(review,db.query("SELECT * FROM review_reports WHERE review_id=? ORDER BY created_at,id",REPORT,id),
            db.query("SELECT decision,note,created_at FROM review_moderation WHERE review_id=? ORDER BY created_at,id",(r,n)->new ModerationAction(r.getString(1),r.getString(2),in.degloorone.platform.config.MysqlJdbcConfig.utc(r,3)),id));
    }
    @Transactional public ModerationDetail moderate(UUID actor,UUID id,Moderation body){
        UUID author=db.query("SELECT customer_id FROM reviews WHERE id=? FOR UPDATE",(r,n)->r.getObject(1,UUID.class),id).stream().findFirst().orElseThrow(ReviewService::missing);
        if(author.equals(actor)||Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM reviews r LEFT JOIN businesses b ON b.id=r.business_id LEFT JOIN service_providers p ON p.id=r.provider_id WHERE r.id=? AND (b.owner_id=? OR p.user_id=?))",Boolean.class,id,actor,actor)))throw conflict("Administrator cannot moderate reviews involving their own account");
        String note=body.note().strip();
        ModerationDetail detail=modDetail(id);
        boolean published=detail.review().status().equals("PUBLISHED");
        if(detail.review().openReports()==0&&!detail.history().isEmpty()&&detail.history().getLast().decision().equals(body.decision().name())&&detail.history().getLast().note().equals(note))return detail;
        if(body.decision()==Decision.KEEP&&detail.review().openReports()==0)throw conflict("No open reports on this review");
        if(body.decision()==Decision.HIDE&&!published||body.decision()==Decision.RESTORE&&published)throw conflict("Review already has the requested visibility");
        if(body.decision()==Decision.HIDE||body.decision()==Decision.RESTORE)db.update("UPDATE reviews SET status=? WHERE id=?",body.decision()==Decision.HIDE?"HIDDEN":"PUBLISHED",id);
        db.update("UPDATE review_reports SET resolved_at=now() WHERE review_id=? AND resolved_at IS NULL",id);
        UUID event=UUID.randomUUID();
        db.update("INSERT INTO review_moderation(id,review_id,actor_id,decision,note) VALUES (?,?,?,?,?)",event,id,actor,body.decision().name(),note);
        db.update("INSERT INTO audit_logs(id,actor_id,action,entity_id,details) VALUES (?,?,?,?,?)",UUID.randomUUID(),actor,"REVIEW_MODERATION",id,body.decision().name());
        notifications.emit(author,"moderation:"+event,"REVIEW_MODERATED","Review moderation update","Your review was reviewed by administration.","REVIEW",id);
        return modDetail(id);
    }
}
