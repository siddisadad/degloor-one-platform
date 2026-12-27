package in.degloorone.platform.jobs;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.degloorone.platform.business.BusinessService;
import in.degloorone.platform.jobs.JobController.*;
import in.degloorone.platform.notifications.NotificationService;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class EmploymentService {
    private final JdbcTemplate db;
    private final ObjectMapper json;
    private final NotificationService notifications;
    private static final ZoneId INDIA=ZoneId.of("Asia/Kolkata");
    public EmploymentService(JdbcTemplate db,ObjectMapper json,NotificationService notifications){this.db=db;this.json=json;this.notifications=notifications;}
    public record Employer(UUID id,UUID userId,UUID cityId,String cityName,String name,String area,String phone,String description,String status,String reviewNote){}
    public record Seeker(UUID cityId,String cityName,String name,String phone,String skills,String education,int experienceYears,String summary,boolean alertsEnabled,String alertCategory){}
    public record PublicJob(UUID id,String employerName,UUID cityId,String cityName,String title,String category,String area,String description,String requirements,
        String employmentType,int vacancies,long remainingVacancies,BigDecimal salaryMin,BigDecimal salaryMax,LocalDate applyBy,OffsetDateTime publishedAt,boolean isDemo){}
    public record ManagedJob(PublicJob job,String status,String reviewNote,long applicationCount){}
    public record History(String status,OffsetDateTime at){}
    public record Application(UUID id,UUID jobId,String jobTitle,String employerName,String jobStatus,String status,JsonNode candidate,String coverNote,OffsetDateTime createdAt,List<History> history){}
    public record Summary(long pendingEmployers,long approvedEmployers,long pendingJobs,long publishedJobs,long applications,long hired){}
    private record LockedJob(UUID id,UUID employer,UUID owner,String employerStatus,boolean ownerActive,boolean employerDemo,JobStatus status,LocalDate applyBy,int vacancies,UUID city,String category,String note){}
    private record LockedApplication(UUID seeker,ApplicationStatus status){}
    private static final String EMPLOYER_SQL="SELECT e.*,c.name city_name FROM employer_profiles e JOIN cities c ON c.id=e.city_id ";
    private static final String SEEKER_SQL="SELECT s.*,c.name city_name FROM job_seeker_profiles s JOIN cities c ON c.id=s.city_id ";
    private static final String JOB_SQL="SELECT j.*,e.name employer_name,e.city_id,c.name city_name,e.user_id employer_user,e.status employer_status,u.active owner_active,"+
        "e.is_demo AS employer_is_demo,COALESCE(counts.total,0) application_count,COALESCE(counts.hired,0) hired_count FROM jobs j JOIN employer_profiles e ON e.id=j.employer_id JOIN cities c ON c.id=e.city_id JOIN users u ON u.id=e.user_id "+
        "LEFT JOIN (SELECT job_id,COUNT(*) total,SUM(CASE WHEN status='HIRED' THEN 1 ELSE 0 END) hired FROM job_applications GROUP BY job_id) counts ON counts.job_id=j.id ";
    private static final String LIVE="j.status='PUBLISHED' AND e.status='APPROVED' AND (u.active OR e.is_demo) AND j.apply_by >= ? AND COALESCE(counts.hired,0)<j.vacancies";
    private static final String APP_SQL="SELECT a.*,j.title job_title,j.status job_status,e.name employer_name,e.user_id employer_user FROM job_applications a JOIN jobs j ON j.id=a.job_id JOIN employer_profiles e ON e.id=j.employer_id ";
    private static final RowMapper<Employer> EMPLOYER=(r,n)->new Employer(r.getObject("id",UUID.class),r.getObject("user_id",UUID.class),r.getObject("city_id",UUID.class),r.getString("city_name"),r.getString("name"),r.getString("area"),r.getString("phone"),r.getString("description"),r.getString("status"),r.getString("review_note"));
    private static final RowMapper<Seeker> SEEKER=(r,n)->new Seeker(r.getObject("city_id",UUID.class),r.getString("city_name"),r.getString("name"),r.getString("phone"),r.getString("skills"),r.getString("education"),r.getInt("experience_years"),r.getString("summary"),r.getBoolean("alerts_enabled"),r.getString("alert_category"));
    private static final RowMapper<PublicJob> PUBLIC=(r,n)->new PublicJob(r.getObject("id",UUID.class),r.getString("employer_name"),r.getObject("city_id",UUID.class),r.getString("city_name"),r.getString("title"),r.getString("category"),r.getString("area"),r.getString("description"),r.getString("requirements"),r.getString("employment_type"),r.getInt("vacancies"),r.getInt("vacancies")-r.getLong("hired_count"),r.getBigDecimal("salary_min"),r.getBigDecimal("salary_max"),r.getObject("apply_by",LocalDate.class),in.degloorone.platform.config.MysqlJdbcConfig.utc(r,"published_at"),r.getBoolean("employer_is_demo"));
    private static final RowMapper<ManagedJob> MANAGED=(r,n)->new ManagedJob(PUBLIC.mapRow(r,n),r.getString("status"),r.getString("review_note"),r.getLong("application_count"));
    private static ResponseStatusException missing(){return new ResponseStatusException(HttpStatus.NOT_FOUND,"Employment record not found");}
    private static ResponseStatusException bad(String message){return new ResponseStatusException(HttpStatus.BAD_REQUEST,message);}
    private static ResponseStatusException conflict(String message){return new ResponseStatusException(HttpStatus.CONFLICT,message);}
    private static ResponseStatusException forbidden(){return new ResponseStatusException(HttpStatus.FORBIDDEN,"Approved employer or candidate required");}
    private static LocalDate today(){return LocalDate.now(INDIA);}
    private static String clean(String value){return Objects.requireNonNullElse(value,"").strip();}
    private void city(UUID city){if(!Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM cities WHERE id=?)",Boolean.class,city)))throw bad("Unknown city");}
    private void role(UUID user,String role){db.update("INSERT INTO user_roles(user_id,role_name) VALUES (?,?) ON DUPLICATE KEY UPDATE user_id=user_id",user,role);}
    private void audit(UUID actor,String action,UUID entity,String details){db.update("INSERT INTO audit_logs(id,actor_id,action,entity_id,details) VALUES (?,?,?,?,?)",UUID.randomUUID(),actor,action,entity,details);}
    private void lockUser(UUID user){if(db.query("SELECT id FROM users WHERE id=? AND active FOR UPDATE",(r,n)->r.getObject(1,UUID.class),user).isEmpty())throw missing();}
    public Employer employer(UUID user){return db.query(EMPLOYER_SQL+"WHERE e.user_id=?",EMPLOYER,user).stream().findFirst().orElseThrow(EmploymentService::missing);}
    private Employer employerById(UUID id){return db.query(EMPLOYER_SQL+"WHERE e.id=?",EMPLOYER,id).stream().findFirst().orElseThrow(EmploymentService::missing);}
    private Employer approved(UUID user){Employer e=employer(user);if(!e.status().equals("APPROVED"))throw forbidden();return e;}
    @Transactional public Employer submitEmployer(UUID user,EmployerInput b){
        lockUser(user);city(b.cityId());
        var existing=db.queryForList("SELECT status FROM employer_profiles WHERE user_id=? FOR UPDATE",String.class,user);
        if(existing.isEmpty())db.update("INSERT INTO employer_profiles(id,user_id,city_id,name,area,phone,description) VALUES (?,?,?,?,?,?,?)",UUID.randomUUID(),user,b.cityId(),clean(b.name()),clean(b.area()),b.phone(),clean(b.description()));
        else{
            if(!Set.of("PENDING","REJECTED").contains(existing.getFirst()))throw conflict("Verified identity changes require administrative review");
            db.update("UPDATE employer_profiles SET city_id=?,name=?,area=?,phone=?,description=?,status='PENDING',review_note=NULL,updated_at=now() WHERE user_id=?",b.cityId(),clean(b.name()),clean(b.area()),b.phone(),clean(b.description()),user);
        }
        return employer(user);
    }
    public List<Employer> employers(String status,int page,int size){
        if(!Set.of("","PENDING","APPROVED","REJECTED").contains(status))throw bad("Unknown verification status");
        return db.query(EMPLOYER_SQL+"WHERE (?='' OR e.status=?) ORDER BY e.updated_at DESC,e.id LIMIT ? OFFSET ?",EMPLOYER,status,status,size,BusinessService.offset(page,size));
    }
    @Transactional public Employer verify(UUID actor,UUID id,Verify b){
        Employer e=employerById(id);if(actor.equals(e.userId()))throw conflict("Cannot verify your own employer profile");
        if(b.decision()==Decision.REJECTED&&clean(b.note()).isEmpty())throw bad("Rejection note required");
        lockUser(e.userId());
        if(db.update("UPDATE employer_profiles SET status=?,review_note=?,updated_at=now() WHERE id=? AND status='PENDING'",b.decision().name(),clean(b.note()),id)!=1)throw conflict("Employer is not pending");
        if(b.decision()==Decision.APPROVED)role(e.userId(),"EMPLOYER");
        audit(actor,"EMPLOYER_VERIFICATION",id,b.decision().name());
        notifications.emit(e.userId(),"employer:"+id+":"+UUID.randomUUID(),"EMPLOYER_VERIFICATION","Employer verification","Your employer application has been reviewed.","EMPLOYER",id);
        return employerById(id);
    }
    public Seeker seeker(UUID user){return db.query(SEEKER_SQL+"WHERE s.user_id=?",SEEKER,user).stream().findFirst().orElseThrow(EmploymentService::missing);}
    @Transactional public Seeker saveSeeker(UUID user,SeekerInput b){
        lockUser(user);city(b.cityId());
        db.update("INSERT INTO job_seeker_profiles(user_id,city_id,name,phone,skills,education,experience_years,summary,alerts_enabled,alert_category) VALUES (?,?,?,?,?,?,?,?,?,?) "+
            "ON DUPLICATE KEY UPDATE city_id=VALUES(city_id),name=VALUES(name),phone=VALUES(phone),skills=VALUES(skills),education=VALUES(education),experience_years=VALUES(experience_years),summary=VALUES(summary),alerts_enabled=VALUES(alerts_enabled),alert_category=VALUES(alert_category),updated_at=now()",
            user,b.cityId(),clean(b.name()),b.phone(),clean(b.skills()),clean(b.education()),b.experienceYears(),clean(b.summary()),b.alertsEnabled(),clean(b.alertCategory()));
        role(user,"JOB_SEEKER");return seeker(user);
    }
    public List<PublicJob> discover(String q,UUID city,String category,Type type,int page,int size){
        if(q.length()>150||category.length()>80)throw bad("Invalid job filters");
        String t=type==null?"":type.name();
        return db.query(JOB_SQL+"WHERE "+LIVE+" AND (? IS NULL OR e.city_id=?) AND (?='' OR lower(j.category)=lower(?)) AND (?='' OR j.employment_type=?) "+
            "AND (?='' OR LOCATE(LOWER(?),LOWER(CONCAT(j.title,' ',j.description,' ',j.requirements,' ',j.category,' ',j.area,' ',e.name)))>0) ORDER BY j.published_at DESC,j.id LIMIT ? OFFSET ?",
            PUBLIC,today(),city,city,category,category,t,t,q,q,size,BusinessService.offset(page,size));
    }
    public PublicJob publicJob(UUID id){return db.query(JOB_SQL+"WHERE j.id=? AND "+LIVE,PUBLIC,id,today()).stream().findFirst().orElseThrow(EmploymentService::missing);}
    private ManagedJob managed(UUID id){return db.query(JOB_SQL+"WHERE j.id=?",MANAGED,id).stream().findFirst().orElseThrow(EmploymentService::missing);}
    public List<ManagedJob> ownJobs(UUID user,int page,int size){
        Employer e=approved(user);
        return db.query(JOB_SQL+"WHERE j.employer_id=? ORDER BY j.updated_at DESC,j.id LIMIT ? OFFSET ?",MANAGED,e.id(),size,BusinessService.offset(page,size));
    }
    public List<ManagedJob> queue(JobStatus status,int page,int size){
        String s=status==null?"":status.name();
        return db.query(JOB_SQL+"WHERE (?='' OR j.status=?) ORDER BY j.updated_at DESC,j.id LIMIT ? OFFSET ?",MANAGED,s,s,size,BusinessService.offset(page,size));
    }
    private LockedJob lockJob(UUID id){
        return db.query("SELECT j.*,e.user_id,e.status employer_status,e.city_id,e.is_demo employer_demo,u.active owner_active FROM jobs j JOIN employer_profiles e ON e.id=j.employer_id JOIN users u ON u.id=e.user_id WHERE j.id=? FOR UPDATE OF j",
            (r,n)->new LockedJob(r.getObject("id",UUID.class),r.getObject("employer_id",UUID.class),r.getObject("user_id",UUID.class),r.getString("employer_status"),r.getBoolean("owner_active"),r.getBoolean("employer_demo"),JobStatus.valueOf(r.getString("status")),r.getObject("apply_by",LocalDate.class),r.getInt("vacancies"),r.getObject("city_id",UUID.class),r.getString("category"),r.getString("review_note")),id).stream().findFirst().orElseThrow(EmploymentService::missing);
    }
    private void own(LockedJob j,UUID user){if(!j.owner().equals(user))throw missing();if(!j.ownerActive()||!j.employerStatus().equals("APPROVED"))throw forbidden();}
    private long hired(UUID job){return db.queryForObject("SELECT count(*) FROM job_applications WHERE job_id=? AND status='HIRED'",Long.class,job);}
    private static void validDeadline(LocalDate deadline){if(deadline.isBefore(today())||deadline.isAfter(today().plusDays(180)))throw bad("Apply-by date must be within the next 180 days (IST)");}
    static boolean editable(JobStatus s){return s==JobStatus.DRAFT||s==JobStatus.REJECTED;}
    @Transactional public ManagedJob saveJob(UUID user,UUID id,JobInput b){
        Employer e=approved(user);validDeadline(b.applyBy());
        if((b.salaryMin()==null)!=(b.salaryMax()==null)||(b.salaryMin()!=null&&b.salaryMax().compareTo(b.salaryMin())<0))throw bad("Provide both monthly INR salary bounds in ascending order, or omit both");
        UUID key=id==null?UUID.randomUUID():id;
        if(id==null)db.update("INSERT INTO jobs(id,employer_id,title,category,area,description,requirements,employment_type,vacancies,salary_min,salary_max,apply_by) VALUES (?,?,?,?,?,?,?,?,?,?,?,?)",
            key,e.id(),clean(b.title()),clean(b.category()),clean(b.area()),clean(b.description()),clean(b.requirements()),b.employmentType().name(),b.vacancies(),b.salaryMin(),b.salaryMax(),b.applyBy());
        else {
            LockedJob j=lockJob(id);own(j,user);if(!editable(j.status()))throw conflict("Only draft or rejected vacancies can be edited");
            db.update("UPDATE jobs SET title=?,category=?,area=?,description=?,requirements=?,employment_type=?,vacancies=?,salary_min=?,salary_max=?,apply_by=?,status='DRAFT',review_note=NULL,updated_at=now() WHERE id=?",
                clean(b.title()),clean(b.category()),clean(b.area()),clean(b.description()),clean(b.requirements()),b.employmentType().name(),b.vacancies(),b.salaryMin(),b.salaryMax(),b.applyBy(),id);
        }
        return managed(key);
    }
    @Transactional public ManagedJob submitJob(UUID user,UUID id){
        LockedJob j=lockJob(id);own(j,user);if(j.status()==JobStatus.PENDING)return managed(id);
        if(!editable(j.status()))throw conflict("Vacancy cannot be submitted");
        validDeadline(j.applyBy());db.update("UPDATE jobs SET status='PENDING',review_note=NULL,updated_at=now() WHERE id=?",id);return managed(id);
    }
    @Transactional public ManagedJob closeJob(UUID user,UUID id){
        LockedJob j=lockJob(id);own(j,user);if(j.status()==JobStatus.CLOSED)return managed(id);
        if(j.status()!=JobStatus.PUBLISHED&&j.status()!=JobStatus.PENDING&&j.status()!=JobStatus.DRAFT&&j.status()!=JobStatus.REJECTED)throw conflict("Vacancy cannot be closed");
        db.update("UPDATE jobs SET status='CLOSED',updated_at=now() WHERE id=?",id);return managed(id);
    }
    @Transactional public ManagedJob moderate(UUID actor,UUID id,Moderate b){
        LockedJob j=lockJob(id);if(actor.equals(j.owner()))throw conflict("Cannot moderate your own vacancy");
        JobStatus target=switch(b.decision()){case PUBLISH->JobStatus.PUBLISHED;case REJECT->JobStatus.REJECTED;case REMOVE->JobStatus.REMOVED;};
        String note=clean(b.note());if(target!=JobStatus.PUBLISHED&&note.isEmpty())throw bad("Moderation note required");
        if(j.status()==target&&Objects.equals(clean(j.note()),note))return managed(id);
        if(target==JobStatus.REMOVED?j.status()!=JobStatus.PUBLISHED:j.status()!=JobStatus.PENDING)throw conflict("Invalid moderation transition");
        if(target==JobStatus.PUBLISHED){if(!j.ownerActive()||!j.employerStatus().equals("APPROVED"))throw conflict("Employer not approved");validDeadline(j.applyBy());}
        db.update("UPDATE jobs SET status=?,review_note=?,updated_at=now(),published_at=CASE WHEN ?='PUBLISHED' THEN now() ELSE published_at END WHERE id=?",target.name(),note,target.name(),id);
        audit(actor,"JOB_MODERATION",id,target.name());
        notifications.emit(j.owner(),"job:"+id+":"+UUID.randomUUID(),"JOB_MODERATION","Vacancy review","Your vacancy review status has changed.","JOB",id);
        if(target==JobStatus.PUBLISHED){
            // One opt-in alert per new vacancy, same city and optional exact category. Honor global inbox preference.
            db.update("INSERT INTO notifications(id,user_id,event_key,event_type,title,message,entity_type,entity_id) "+
                "SELECT UUID(),s.user_id,?,'JOB_ALERT','New local vacancy','A new vacancy matches your job alert preferences.','JOB',? FROM job_seeker_profiles s JOIN users u ON u.id=s.user_id LEFT JOIN notification_preferences p ON p.user_id=s.user_id "+
                "WHERE s.alerts_enabled AND u.active AND s.city_id=? AND (s.alert_category='' OR lower(s.alert_category)=lower(?)) AND s.user_id<>? AND COALESCE(p.in_app_enabled,true) ON DUPLICATE KEY UPDATE notifications.event_key=notifications.event_key",
                "job-alert:"+id,id,j.city(),j.category(),j.owner());
        }
        if(target==JobStatus.REMOVED){
            db.query("SELECT id,seeker_id FROM job_applications WHERE job_id=? AND status IN ('APPLIED','SHORTLISTED','INTERVIEW')",r->{
                UUID app=r.getObject(1,UUID.class);
                // Freeze the recruitment process; applicant may still withdraw or employer close as rejected.
                notifications.emit(r.getObject(2,UUID.class),"job-removed:"+app,"JOB_REMOVED","Vacancy removed","A vacancy you applied for was removed. You may withdraw your application.","JOB_APPLICATION",app);
            },id);
        }
        return managed(id);
    }
    @Transactional public Application apply(UUID user,UUID id,Apply b){
        if(db.query("SELECT id FROM users WHERE id=? AND active FOR UPDATE",(r,n)->r.getObject(1,UUID.class),user).isEmpty())throw missing();
        LockedJob j=lockJob(id);if(j.owner().equals(user))throw conflict("Cannot apply to your own vacancy");if(j.employerDemo())throw conflict("Demo vacancies do not accept applications");
        String note=clean(b.coverNote());
        var existing=db.query("SELECT id,cover_note FROM job_applications WHERE job_id=? AND seeker_id=?",(r,n)->Map.entry(r.getObject(1,UUID.class),r.getString(2)),id,user);
        if(!existing.isEmpty()){
            if(!existing.getFirst().getValue().equals(note))throw conflict("An application already exists for this vacancy");
            return application(user,existing.getFirst().getKey());
        }
        if(j.status()!=JobStatus.PUBLISHED||!j.ownerActive()||!j.employerStatus().equals("APPROVED")||j.applyBy().isBefore(today())||hired(id)>=j.vacancies())throw conflict("Vacancy is not accepting applications");
        if(db.query("SELECT user_id FROM job_seeker_profiles WHERE user_id=? FOR SHARE",(r,n)->r.getObject(1,UUID.class),user).isEmpty())throw conflict("Create a job seeker profile first");
        Seeker s=seeker(user);UUID app=UUID.randomUUID();
        JsonNode snapshot=json.valueToTree(Map.of("name",s.name(),"phone",s.phone(),"cityName",s.cityName(),"skills",s.skills(),"education",s.education(),"experienceYears",s.experienceYears(),"summary",s.summary()));
        db.update("INSERT INTO job_applications(id,job_id,seeker_id,candidate_snapshot,cover_note) VALUES (?,?,?,CAST(? AS JSON),?)",app,id,user,snapshot.toString(),note);
        history(app,ApplicationStatus.APPLIED);
        notifications.emit(j.owner(),"application:"+app+":APPLIED","JOB_APPLICATION_UPDATE","New job application","A candidate applied to your vacancy.","JOB_APPLICATION",app);
        notifications.emit(user,"application:"+app+":APPLIED","JOB_APPLICATION_UPDATE","Application submitted","Your application has been received.","JOB_APPLICATION",app);
        return application(user,app);
    }
    private void history(UUID id,ApplicationStatus status){db.update("INSERT INTO job_application_history(id,application_id,status) VALUES (?,?,?)",UUID.randomUUID(),id,status.name());}
    private Application row(java.sql.ResultSet r,int n,UUID viewer)throws java.sql.SQLException{
        UUID id=r.getObject("id",UUID.class);boolean seeker=viewer.equals(r.getObject("seeker_id",UUID.class));
        boolean reveal=seeker||!r.getString("status").equals("WITHDRAWN");JsonNode snapshot=null;
        if(reveal)try{snapshot=json.readTree(r.getString("candidate_snapshot"));}catch(Exception e){throw new IllegalStateException("Invalid candidate snapshot",e);}
        var history=db.query("SELECT status,created_at FROM job_application_history WHERE application_id=? ORDER BY created_at,id",(h,i)->new History(h.getString(1),in.degloorone.platform.config.MysqlJdbcConfig.utc(h,2)),id);
        return new Application(id,r.getObject("job_id",UUID.class),r.getString("job_title"),r.getString("employer_name"),r.getString("job_status"),r.getString("status"),snapshot,reveal?r.getString("cover_note"):null,in.degloorone.platform.config.MysqlJdbcConfig.utc(r,"created_at"),history);
    }
    public Application application(UUID user,UUID id){
        return db.query(APP_SQL+"WHERE a.id=? AND (a.seeker_id=? OR e.user_id=?)",(r,n)->row(r,n,user),id,user,user).stream().findFirst().orElseThrow(EmploymentService::missing);
    }
    public List<Application> myApplications(UUID user,int page,int size){return db.query(APP_SQL+"WHERE a.seeker_id=? ORDER BY a.created_at DESC,a.id LIMIT ? OFFSET ?",(r,n)->row(r,n,user),user,size,BusinessService.offset(page,size));}
    public List<Application> candidates(UUID user,UUID id,int page,int size){
        if(!Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM jobs j JOIN employer_profiles e ON e.id=j.employer_id WHERE j.id=? AND e.user_id=? AND e.status='APPROVED')",Boolean.class,id,user)))throw missing();
        return db.query(APP_SQL+"WHERE a.job_id=? AND e.user_id=? ORDER BY a.created_at DESC,a.id LIMIT ? OFFSET ?",(r,n)->row(r,n,user),id,user,size,BusinessService.offset(page,size));
    }
    static boolean allowed(ApplicationStatus current,ApplicationStatus next,boolean seeker,boolean removed){
        if(Set.of(ApplicationStatus.HIRED,ApplicationStatus.REJECTED,ApplicationStatus.WITHDRAWN).contains(current))return false;
        if(seeker)return next==ApplicationStatus.WITHDRAWN;
        if(next==ApplicationStatus.REJECTED)return true;
        if(removed)return false;
        return switch(current){
            case APPLIED -> next==ApplicationStatus.SHORTLISTED;
            case SHORTLISTED -> next==ApplicationStatus.INTERVIEW||next==ApplicationStatus.HIRED;
            case INTERVIEW -> next==ApplicationStatus.HIRED;
            default -> false;
        };
    }
    @Transactional public Application transition(UUID user,UUID id,ApplicationStatus next){
        UUID job=db.query(APP_SQL+"WHERE a.id=? AND (a.seeker_id=? OR e.user_id=?)",(r,n)->r.getObject("job_id",UUID.class),id,user,user).stream().findFirst().orElseThrow(EmploymentService::missing);
        LockedJob j=lockJob(job);
        LockedApplication a=db.query("SELECT * FROM job_applications WHERE id=? FOR UPDATE",(r,n)->new LockedApplication(r.getObject("seeker_id",UUID.class),ApplicationStatus.valueOf(r.getString("status"))),id).stream().findFirst().orElseThrow(EmploymentService::missing);
        boolean candidate=user.equals(a.seeker());if(!candidate)own(j,user);
        if(a.status()==next)return application(user,id);
        if(!allowed(a.status(),next,candidate,j.status()==JobStatus.REMOVED))throw conflict("Invalid application status transition");
        if(next==ApplicationStatus.HIRED&&hired(job)>=j.vacancies())throw conflict("All vacancy positions have been filled");
        db.update("UPDATE job_applications SET status=?,updated_at=now() WHERE id=?",next.name(),id);history(id,next);
        UUID recipient=candidate?j.owner():a.seeker();
        notifications.emit(recipient,"application:"+id+":"+next.name(),"JOB_APPLICATION_UPDATE","Application update","Application status: "+next.name().replace('_',' ').toLowerCase(Locale.ROOT)+".","JOB_APPLICATION",id);
        return application(user,id);
    }
    public Summary summary(){return db.queryForObject("SELECT (SELECT count(*) FROM employer_profiles WHERE status='PENDING'),(SELECT count(*) FROM employer_profiles WHERE status='APPROVED'),"+
        "(SELECT count(*) FROM jobs WHERE status='PENDING'),(SELECT count(*) FROM jobs WHERE status='PUBLISHED'),(SELECT count(*) FROM job_applications),(SELECT count(*) FROM job_applications WHERE status='HIRED')",
        (r,n)->new Summary(r.getLong(1),r.getLong(2),r.getLong(3),r.getLong(4),r.getLong(5),r.getLong(6)));}
}
