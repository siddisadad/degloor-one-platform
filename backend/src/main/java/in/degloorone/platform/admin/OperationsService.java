package in.degloorone.platform.admin;

import in.degloorone.platform.business.BusinessService;
import in.degloorone.platform.config.RequestRateLimiter;
import in.degloorone.platform.notifications.NotificationService;
import in.degloorone.platform.admin.OperationsController.*;
import java.time.OffsetDateTime;
import java.lang.management.ManagementFactory;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OperationsService {
    private final JdbcTemplate db;
    private final NotificationService notifications;
    private final RequestRateLimiter limiter;
    public OperationsService(JdbcTemplate db,NotificationService notifications,RequestRateLimiter limiter){this.db=db;this.notifications=notifications;this.limiter=limiter;}
    public record Account(UUID id,String email,String displayName,boolean active,List<String> roles,long activeSessions,OffsetDateTime createdAt){}
    public record Business(UUID id,UUID ownerId,String name,String category,String area,String status,String reviewNote,long openOrders,OffsetDateTime updatedAt){}
    public record Case(UUID id,String subject,String status,String priority,UUID assignedAdminId,String assignedAdminName,boolean overdue,OffsetDateTime createdAt,OffsetDateTime updatedAt){}
    public record Audit(UUID id,UUID actorId,String action,UUID entityId,String details,OffsetDateTime createdAt){}
    public record Settings(String publicNotice,int supportSlaHours,long revision,OffsetDateTime updatedAt){}
    public record Summary(long accounts,long suspendedAccounts,long activeSessions,long expiredSessions,long pendingBusinesses,long approvedBusinesses,long suspendedBusinesses,long openOrders,long openCases,long overdueCases,long unassignedCases,long reportedReviews,String databaseStatus,long uptimeSeconds,long rateLimitedRequests){}
    private static final Set<String> ROLES=Set.of("","CUSTOMER","BUSINESS_OWNER","BUSINESS_STAFF","SERVICE_PROVIDER","DELIVERY_PARTNER","JOB_SEEKER","EMPLOYER","ADMIN","SUPER_ADMIN");
    private static final String ACCOUNT_SQL="SELECT u.id,u.email,u.display_name,u.active,u.created_at,(SELECT GROUP_CONCAT(role_name ORDER BY role_name SEPARATOR ',') FROM user_roles WHERE user_id=u.id) roles,(SELECT count(*) FROM sessions s WHERE s.user_id=u.id AND s.refresh_expires_at>now()) active_sessions FROM users u ";
    private static final RowMapper<Account> ACCOUNT=(r,n)->new Account(r.getObject("id",UUID.class),r.getString("email"),r.getString("display_name"),r.getBoolean("active"),r.getString("roles")==null?List.of():List.of(r.getString("roles").split(",")),r.getLong("active_sessions"),in.degloorone.platform.config.MysqlJdbcConfig.utc(r,"created_at"));
    private static final String BUSINESS_SQL="SELECT b.*,(SELECT count(*) FROM orders o WHERE o.business_id=b.id AND o.status NOT IN ('COMPLETED','CANCELLED')) open_orders FROM businesses b ";
    private static final RowMapper<Business> BUSINESS=(r,n)->new Business(r.getObject("id",UUID.class),r.getObject("owner_id",UUID.class),r.getString("name"),r.getString("category"),r.getString("area"),r.getString("status"),r.getString("review_note"),r.getLong("open_orders"),in.degloorone.platform.config.MysqlJdbcConfig.utc(r,"updated_at"));
    private static final String OVERDUE="(c.status<>'RESOLVED' AND DATE_ADD(c.created_at,INTERVAL ps.support_sla_hours HOUR)<UTC_TIMESTAMP(6))";
    private static final String CASE_SQL="SELECT c.id,c.subject,c.status,c.priority,c.assigned_admin_id,u.display_name assigned_admin_name,c.created_at,c.updated_at,"+OVERDUE+" overdue FROM complaints c CROSS JOIN platform_settings ps LEFT JOIN users u ON u.id=c.assigned_admin_id ";
    private static final RowMapper<Case> CASE=(r,n)->new Case(r.getObject("id",UUID.class),r.getString("subject"),r.getString("status"),r.getString("priority"),r.getObject("assigned_admin_id",UUID.class),r.getString("assigned_admin_name"),r.getBoolean("overdue"),in.degloorone.platform.config.MysqlJdbcConfig.utc(r,"created_at"),in.degloorone.platform.config.MysqlJdbcConfig.utc(r,"updated_at"));
    private static final RowMapper<Settings> SETTINGS=(r,n)->new Settings(r.getString("public_notice"),r.getInt("support_sla_hours"),r.getLong("revision"),in.degloorone.platform.config.MysqlJdbcConfig.utc(r,"updated_at"));
    private static ResponseStatusException bad(String msg){return new ResponseStatusException(HttpStatus.BAD_REQUEST,msg);}
    private static ResponseStatusException conflict(String msg){return new ResponseStatusException(HttpStatus.CONFLICT,msg);}
    private static ResponseStatusException forbidden(){return new ResponseStatusException(HttpStatus.FORBIDDEN,"Administrative permission denied");}
    private static ResponseStatusException missing(){return new ResponseStatusException(HttpStatus.NOT_FOUND,"Resource not found");}
    private void audit(UUID actor,String action,UUID target,String details){db.update("INSERT INTO audit_logs(id,actor_id,action,entity_id,details) VALUES (?,?,?,?,?)",UUID.randomUUID(),actor,action,target,details);}
    private static boolean privileged(Account a){return a.roles().contains("ADMIN")||a.roles().contains("SUPER_ADMIN");}
    // Serialize access/role/assignment/settings changes before taking row locks. Recheck actor roles in the transaction.
    private Account administrator(UUID actor){
        db.queryForObject("SELECT id FROM platform_settings WHERE id=1 FOR UPDATE",Integer.class);
        if(db.query("SELECT id FROM users WHERE id=? AND active FOR SHARE",(r,n)->r.getObject(1,UUID.class),actor).isEmpty())throw forbidden();
        Account a=account(actor);
        if(!a.active()||!privileged(a))throw forbidden();
        return a;
    }
    private Account account(UUID id){return db.query(ACCOUNT_SQL+"WHERE u.id=?",ACCOUNT,id).stream().findFirst().orElseThrow(OperationsService::missing);}
    private Account target(Account actor,UUID id){
        if(actor.id().equals(id))throw conflict("You cannot change your own administrative access");
        if(db.query("SELECT id FROM users WHERE id=? FOR UPDATE",(r,n)->r.getObject(1,UUID.class),id).isEmpty())throw missing();
        Account subject=account(id);
        if(subject.roles().contains("SUPER_ADMIN")||privileged(subject)&&!actor.roles().contains("SUPER_ADMIN"))throw forbidden();
        return subject;
    }
    public List<Account> accounts(String q,String role,Boolean active,int page,int size){
        if(q.length()>150||!ROLES.contains(role))throw bad("Invalid account filter");
        return db.query(ACCOUNT_SQL+"WHERE (?='' OR LOCATE(LOWER(?),LOWER(CONCAT(u.email,' ',u.display_name)))>0) AND (?='' OR EXISTS(SELECT 1 FROM user_roles ur WHERE ur.user_id=u.id AND ur.role_name=?)) AND (? IS NULL OR u.active=?) ORDER BY u.created_at DESC,u.id LIMIT ? OFFSET ?",ACCOUNT,q,q,role,role,active,active,size,BusinessService.offset(page,size));
    }
    // Keep potentially stranded workflows out of the initial account-suspension operation.
    private boolean hasWork(UUID id){
        return Boolean.TRUE.equals(db.queryForObject("""
            SELECT EXISTS(SELECT 1 FROM businesses WHERE owner_id=?)
            OR EXISTS(SELECT 1 FROM service_providers WHERE user_id=?)
            OR EXISTS(SELECT 1 FROM delivery_partners WHERE user_id=?)
            OR EXISTS(SELECT 1 FROM employer_profiles WHERE user_id=?)
            OR EXISTS(SELECT 1 FROM orders WHERE customer_id=? AND status NOT IN ('COMPLETED','CANCELLED'))
            OR EXISTS(SELECT 1 FROM service_requests WHERE customer_id=? AND status NOT IN ('COMPLETED','DECLINED','CANCELLED'))
            OR EXISTS(SELECT 1 FROM job_applications WHERE seeker_id=? AND status IN ('APPLIED','SHORTLISTED','INTERVIEW'))
            """,Boolean.class,id,id,id,id,id,id,id));
    }
    @Transactional public Account access(UUID actor,UUID id,AccessInput body){
        Account authority=administrator(actor),subject=target(authority,id);
        boolean active=body.access()==Access.ACTIVE;
        if(privileged(subject))throw conflict("Revoke administrator role before changing account access");
        if(subject.active()==active)return subject;
        if(!active&&hasWork(id))throw conflict("Resolve ongoing work or use the specialist verification queue before suspending this account");
        db.update("UPDATE users SET active=?,updated_at=now() WHERE id=?",active,id);
        db.update("DELETE FROM sessions WHERE user_id=?",id);
        audit(actor,"ACCOUNT_ACCESS",id,body.access().name()+": "+body.reason().strip());
        return account(id);
    }
    @Transactional public Account role(UUID actor,UUID id,RoleInput body){
        Account authority=administrator(actor);
        if(!authority.roles().contains("SUPER_ADMIN"))throw forbidden();
        Account subject=target(authority,id);
        boolean grant=body.action()==AdminRole.GRANT;
        if(grant&&!subject.active())throw conflict("Activate this account before granting administrator access");
        if(subject.roles().contains("ADMIN")==grant)return subject;
        if(grant)db.update("INSERT INTO user_roles(user_id,role_name) VALUES (?,'ADMIN')",id);
        else{
            db.update("DELETE FROM user_roles WHERE user_id=? AND role_name='ADMIN'",id);
            db.update("UPDATE complaints SET assigned_admin_id=NULL,updated_at=now() WHERE assigned_admin_id=? AND status<>'RESOLVED'",id);
        }
        db.update("DELETE FROM sessions WHERE user_id=?",id);
        audit(actor,"ADMIN_ROLE",id,body.action().name()+": "+body.reason().strip());
        return account(id);
    }
    @Transactional public Account revoke(UUID actor,UUID id,String reason){
        Account authority=administrator(actor);target(authority,id);
        int removed=db.update("DELETE FROM sessions WHERE user_id=?",id);
        audit(actor,"SESSION_REVOKE",id,removed+" revoked: "+reason.strip());return account(id);
    }
    public List<Business> businesses(String q,String status,int page,int size){
        if(q.length()>150||!Set.of("","PENDING","APPROVED","REJECTED","CHANGES_REQUESTED","SUSPENDED").contains(status))throw bad("Invalid business filter");
        return db.query(BUSINESS_SQL+"WHERE (?='' OR LOCATE(LOWER(?),LOWER(CONCAT(b.name,' ',b.category,' ',b.area)))>0) AND (?='' OR b.status=?) ORDER BY b.updated_at DESC,b.id LIMIT ? OFFSET ?",BUSINESS,q,q,status,status,size,BusinessService.offset(page,size));
    }
    private Business business(UUID id){return db.query(BUSINESS_SQL+"WHERE b.id=?",BUSINESS,id).stream().findFirst().orElseThrow(OperationsService::missing);}
    @Transactional public Business businessAccess(UUID actor,UUID id,BusinessInput input){
        administrator(actor);
        Business initial=business(id);
        db.queryForObject("SELECT id FROM users WHERE id=? FOR SHARE",UUID.class,initial.ownerId());
        if(db.query("SELECT id FROM businesses WHERE id=? FOR UPDATE",(r,n)->r.getObject(1,UUID.class),id).isEmpty())throw missing();
        Business old=business(id);
        if(old.ownerId().equals(actor))throw conflict("You cannot moderate your own business");
        String next=input.status().name();
        if(old.status().equals(next))return old;
        if(!Set.of("APPROVED","SUSPENDED").contains(old.status()))throw conflict("Use the verification queue for pending or rejected businesses");
        if(next.equals("SUSPENDED")&&old.openOrders()>0)throw conflict("Complete or cancel open orders before suspending the business");
        if(next.equals("APPROVED")&&!Boolean.TRUE.equals(db.queryForObject("SELECT active FROM users WHERE id=?",Boolean.class,old.ownerId())))throw conflict("The owner account is inactive");
        db.update("UPDATE businesses SET status=?,review_note=?,updated_at=now() WHERE id=?",next,input.reason().strip(),id);
        UUID event=UUID.randomUUID();
        audit(actor,"BUSINESS_ACCESS",id,next+": "+input.reason().strip());
        notifications.emit(old.ownerId(),"business-access:"+event,"BUSINESS_ACCESS","Business verification update","Your business access status changed.","BUSINESS",id);
        return business(id);
    }
    public Settings settings(){return db.queryForObject("SELECT * FROM platform_settings WHERE id=1",SETTINGS);}
    @Transactional public Settings settings(UUID actor,SettingsInput body){
        administrator(actor);
        Settings old=settings();
        if(old.revision()!=body.revision())throw conflict("Settings changed. Reload before saving");
        String notice=body.publicNotice().strip();
        if(old.publicNotice().equals(notice)&&old.supportSlaHours()==body.supportSlaHours())return old;
        db.update("UPDATE platform_settings SET public_notice=?,support_sla_hours=?,revision=revision+1,updated_at=now() WHERE id=1",notice,body.supportSlaHours());
        audit(actor,"PLATFORM_SETTINGS",UUID.fromString("80000000-0000-4000-8000-000000000001"),"Support SLA hours "+old.supportSlaHours()+" -> "+body.supportSlaHours()+"; notice changed="+!old.publicNotice().equals(notice));
        return settings();
    }
    public List<Case> cases(String status,Priority priority,UUID assignee,boolean overdue,int page,int size){
        if(!Set.of("","OPEN","IN_REVIEW","RESOLVED").contains(status))throw bad("Invalid complaint status");
        String p=priority==null?"":priority.name();
        return db.query(CASE_SQL+"WHERE (?='' OR c.status=?) AND (?='' OR c.priority=?) AND (? IS NULL OR c.assigned_admin_id=?) AND (NOT ? OR "+OVERDUE+") ORDER BY CASE c.priority WHEN 'URGENT' THEN 0 WHEN 'HIGH' THEN 1 WHEN 'NORMAL' THEN 2 ELSE 3 END,c.created_at,c.id LIMIT ? OFFSET ?",CASE,status,status,p,p,assignee,assignee,overdue,size,BusinessService.offset(page,size));
    }
    private Case caseById(UUID id){return db.query(CASE_SQL+"WHERE c.id=?",CASE,id).stream().findFirst().orElseThrow(OperationsService::missing);}
    @Transactional public Case assign(UUID actor,UUID id,CaseInput input){
        administrator(actor);
        UUID reporter=db.query("SELECT reporter_id FROM complaints WHERE id=? FOR UPDATE",(r,n)->r.getObject(1,UUID.class),id).stream().findFirst().orElseThrow(OperationsService::missing);
        Case old=caseById(id);
        if(reporter.equals(actor)||reporter.equals(input.assignedAdminId()))throw conflict("An administrator cannot handle their own complaint");
        if(old.status().equals("RESOLVED"))throw conflict("Resolved complaints cannot be reassigned");
        if(input.assignedAdminId()!=null){
            Account assignee=account(input.assignedAdminId());
            if(!assignee.active()||!privileged(assignee))throw bad("Choose an active administrator");
        }
        if(old.priority().equals(input.priority().name())&&Objects.equals(old.assignedAdminId(),input.assignedAdminId()))return old;
        db.update("UPDATE complaints SET priority=?,assigned_admin_id=?,updated_at=now() WHERE id=?",input.priority().name(),input.assignedAdminId(),id);
        audit(actor,"COMPLAINT_TRIAGE",id,input.priority()+" / "+Objects.toString(input.assignedAdminId(),"UNASSIGNED")+": "+input.reason().strip());
        return caseById(id);
    }
    public List<Audit> audit(String action,UUID actor,UUID entity,int page,int size){
        if(action.length()>80)throw bad("Invalid audit action");
        return db.query("SELECT * FROM audit_logs WHERE (?='' OR action=?) AND (? IS NULL OR actor_id=?) AND (? IS NULL OR entity_id=?) ORDER BY created_at DESC,id LIMIT ? OFFSET ?",(r,n)->new Audit(r.getObject("id",UUID.class),r.getObject("actor_id",UUID.class),r.getString("action"),r.getObject("entity_id",UUID.class),r.getString("details"),in.degloorone.platform.config.MysqlJdbcConfig.utc(r,"created_at")),action,action,actor,actor,entity,entity,size,BusinessService.offset(page,size));
    }
    @Transactional public int cleanup(UUID actor){
        administrator(actor);
        int count=db.update("DELETE FROM sessions WHERE refresh_expires_at<=UTC_TIMESTAMP(6)");
        audit(actor,"SESSION_CLEANUP",UUID.fromString("80000000-0000-4000-8000-000000000001"),"Expired sessions removed: "+count);return count;
    }
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ) public Summary summary(){
        return db.queryForObject("""
            SELECT (SELECT count(*) FROM users),(SELECT count(*) FROM users WHERE NOT active),
              (SELECT count(*) FROM sessions WHERE refresh_expires_at>now()),(SELECT count(*) FROM sessions WHERE refresh_expires_at<=now()),
              (SELECT count(*) FROM businesses WHERE status='PENDING'),(SELECT count(*) FROM businesses WHERE status='APPROVED'),(SELECT count(*) FROM businesses WHERE status='SUSPENDED'),
              (SELECT count(*) FROM orders WHERE status NOT IN ('COMPLETED','CANCELLED')),(SELECT count(*) FROM complaints WHERE status<>'RESOLVED'),
              (SELECT count(*) FROM complaints c CROSS JOIN platform_settings ps WHERE """+OVERDUE+"""
              ),(SELECT count(*) FROM complaints WHERE status<>'RESOLVED' AND assigned_admin_id IS NULL),
              (SELECT count(DISTINCT review_id) FROM review_reports WHERE resolved_at IS NULL)
            """,(r,n)->new Summary(r.getLong(1),r.getLong(2),r.getLong(3),r.getLong(4),r.getLong(5),r.getLong(6),r.getLong(7),r.getLong(8),r.getLong(9),r.getLong(10),r.getLong(11),r.getLong(12),"UP",ManagementFactory.getRuntimeMXBean().getUptime()/1000,limiter.rejected()));
    }
}
