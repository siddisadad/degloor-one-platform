package in.degloorone.platform.support;

import in.degloorone.platform.business.BusinessService;
import in.degloorone.platform.notifications.NotificationService;
import in.degloorone.platform.support.SupportController.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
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
public class SupportService {
    private final JdbcTemplate db;private final NotificationService notifications;
    public SupportService(JdbcTemplate db,NotificationService notifications){this.db=db;this.notifications=notifications;}
    public record Summary(UUID id,UUID orderId,UUID serviceRequestId,String subject,String status,OffsetDateTime createdAt,OffsetDateTime updatedAt){}
    public record History(String status,String response,OffsetDateTime at){}
    public record Detail(Summary summary,String description,List<History> history){}
    public record Monitor(long pendingProviders,long approvedProviders,long activeCategories,long openServiceRequests,long completedServices,long reportedReviews,long openComplaints){}
    private static final RowMapper<Summary> SUMMARY=(r,n)->new Summary(r.getObject("id",UUID.class),r.getObject("order_id",UUID.class),r.getObject("service_request_id",UUID.class),r.getString("subject"),r.getString("status"),in.degloorone.platform.config.MysqlJdbcConfig.utc(r,"created_at"),in.degloorone.platform.config.MysqlJdbcConfig.utc(r,"updated_at"));
    private static ResponseStatusException missing(){return new ResponseStatusException(HttpStatus.NOT_FOUND,"Complaint or linked transaction not found");}
    private static ResponseStatusException conflict(String msg){return new ResponseStatusException(HttpStatus.CONFLICT,msg);}
    private static String digest(String value){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}}
    @Transactional public Detail create(UUID user,Input body){
        if(body.orderId()!=null&&body.serviceRequestId()!=null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Choose one linked transaction or general support");
        db.queryForObject("SELECT id FROM users WHERE id=? AND active FOR UPDATE",UUID.class,user);
        String subject=body.subject().strip(),description=body.description().strip();
        String fp=digest(body.orderId()+":"+body.serviceRequestId()+":"+subject.length()+":"+subject+":"+description);
        var prior=db.query("SELECT id,request_fingerprint FROM complaints WHERE reporter_id=? AND idempotency_key=?",(r,n)->Map.entry(r.getObject(1,UUID.class),r.getString(2)),user,body.idempotencyKey());
        if(!prior.isEmpty()){if(!prior.getFirst().getValue().equals(fp))throw conflict("Idempotency key already used for a different complaint");return view(prior.getFirst().getKey());}
        if(body.orderId()!=null&&!Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM orders o JOIN businesses b ON b.id=o.business_id WHERE o.id=? AND (o.customer_id=? OR b.owner_id=?))",Boolean.class,body.orderId(),user,user)))throw missing();
        if(body.serviceRequestId()!=null&&!Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM service_requests r JOIN service_providers p ON p.id=r.provider_id WHERE r.id=? AND (r.customer_id=? OR p.user_id=?))",Boolean.class,body.serviceRequestId(),user,user)))throw missing();
        UUID id=UUID.randomUUID();db.update("INSERT INTO complaints(id,reporter_id,order_id,service_request_id,subject,description,status,idempotency_key,request_fingerprint) VALUES (?,?,?,?,?,?,'OPEN',?,?)",id,user,body.orderId(),body.serviceRequestId(),subject,description,body.idempotencyKey(),fp);
        history(id,user,Status.OPEN,"");notice(user,id,Status.OPEN);return view(id);
    }
    public List<Summary> mine(UUID user,int page,int size){return db.query("SELECT * FROM complaints WHERE reporter_id=? ORDER BY updated_at DESC,id LIMIT ? OFFSET ?",SUMMARY,user,size,BusinessService.offset(page,size));}
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ) public Detail detail(UUID user,UUID id){
        if(!Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM complaints WHERE id=? AND reporter_id=?)",Boolean.class,id,user)))throw missing();return view(id);
    }
    public List<Summary> queue(String status,int page,int size){
        if(!Set.of("","OPEN","IN_REVIEW","RESOLVED").contains(status))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Unknown complaint status");
        return db.query("SELECT * FROM complaints WHERE (?='' OR status=?) ORDER BY updated_at DESC,id LIMIT ? OFFSET ?",SUMMARY,status,status,size,BusinessService.offset(page,size));
    }
    public Detail view(UUID id){
        var summary=db.query("SELECT * FROM complaints WHERE id=?",SUMMARY,id).stream().findFirst().orElseThrow(SupportService::missing);
        String description=db.queryForObject("SELECT description FROM complaints WHERE id=?",String.class,id);
        return new Detail(summary,description,db.query("SELECT status,response,created_at FROM complaint_history WHERE complaint_id=? ORDER BY created_at,id",(r,n)->new History(r.getString(1),r.getString(2),in.degloorone.platform.config.MysqlJdbcConfig.utc(r,3)),id));
    }
    @Transactional public Detail update(UUID actor,UUID id,Update body){
        var row=db.query("SELECT reporter_id,status FROM complaints WHERE id=? FOR UPDATE",(r,n)->Map.entry(r.getObject(1,UUID.class),Status.valueOf(r.getString(2))),id).stream().findFirst().orElseThrow(SupportService::missing);
        if(row.getKey().equals(actor))throw conflict("Administrator cannot resolve their own complaint");
        Status from=row.getValue(),to=body.status();String response=body.response().strip();
        if(from==to){Detail detail=view(id);if(detail.history().getLast().response().equals(response))return detail;throw conflict("Status already recorded");}
        if(!(from==Status.OPEN&&(to==Status.IN_REVIEW||to==Status.RESOLVED)||from==Status.IN_REVIEW&&to==Status.RESOLVED))throw conflict("Complaint status transition not allowed");
        db.update("UPDATE complaints SET status=?,updated_at=now() WHERE id=?",to.name(),id);history(id,actor,to,response);
        db.update("INSERT INTO audit_logs(id,actor_id,action,entity_id,details) VALUES (?,?,?,?,?)",UUID.randomUUID(),actor,"COMPLAINT_STATUS",id,to.name());notice(row.getKey(),id,to);return view(id);
    }
    private void history(UUID id,UUID actor,Status status,String response){db.update("INSERT INTO complaint_history(id,complaint_id,actor_id,status,response) VALUES (?,?,?,?,?)",UUID.randomUUID(),id,actor,status.name(),response);}
    private void notice(UUID user,UUID id,Status status){notifications.emit(user,"complaint:"+id+":"+status,"COMPLAINT_"+status,"Support update","Complaint status: "+status.name().replace('_',' ').toLowerCase(Locale.ROOT)+".","COMPLAINT",id);}
    public Monitor monitor(){
        return db.queryForObject("SELECT (SELECT count(*) FROM service_providers WHERE status='PENDING'),(SELECT count(*) FROM service_providers WHERE status='APPROVED'),(SELECT count(*) FROM service_categories WHERE active),(SELECT count(*) FROM service_requests WHERE status IN ('REQUESTED','ACCEPTED','IN_PROGRESS','AWAITING_CONFIRMATION')),(SELECT count(*) FROM service_requests WHERE status='COMPLETED'),(SELECT count(DISTINCT review_id) FROM review_reports WHERE resolved_at IS NULL),(SELECT count(*) FROM complaints WHERE status<>'RESOLVED')",(r,n)->new Monitor(r.getLong(1),r.getLong(2),r.getLong(3),r.getLong(4),r.getLong(5),r.getLong(6),r.getLong(7)));
    }
}
