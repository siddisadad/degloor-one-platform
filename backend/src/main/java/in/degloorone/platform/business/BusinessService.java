package in.degloorone.platform.business;
import in.degloorone.platform.notifications.NotificationService;
import java.time.LocalDate;
import java.util.*;
import org.springframework.jdbc.core.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
@Service
public class BusinessService {
    private final JdbcTemplate db;private final NotificationService notifications;
    public BusinessService(JdbcTemplate db,NotificationService notifications){this.db=db;this.notifications=notifications;}
    public enum Decision { APPROVED, REJECTED, CHANGES_REQUESTED }
    public record City(UUID id,String name,String state,String country){}
    public record PublicBusiness(UUID id,UUID cityId,String name,String category,String area,String address,String description,boolean verified,boolean isDemo,String publicPhone,String openingHours){}
    public record CommunityListing(UUID id,UUID cityId,String name,String category,String area,String address,String sourceName,String sourceUrl,LocalDate sourceCheckedAt){}
    public record OwnBusiness(UUID id,UUID ownerId,UUID cityId,String name,String category,String area,String address,String description,String status,String reviewNote,String publicPhone,String openingHours){}
    private static final RowMapper<OwnBusiness> OWN=(r,n)->new OwnBusiness(r.getObject("id",UUID.class),r.getObject("owner_id",UUID.class),r.getObject("city_id",UUID.class),r.getString("name"),r.getString("category"),r.getString("area"),r.getString("address"),r.getString("description"),r.getString("status"),r.getString("review_note"),r.getString("public_phone"),r.getString("opening_hours"));
    private static final RowMapper<PublicBusiness> PUBLIC=(r,n)->new PublicBusiness(r.getObject("id",UUID.class),r.getObject("city_id",UUID.class),r.getString("name"),r.getString("category"),r.getString("area"),r.getString("address"),r.getString("description"),!r.getBoolean("is_demo"),r.getBoolean("is_demo"),r.getString("public_phone"),r.getString("opening_hours"));
    private static final RowMapper<CommunityListing> COMMUNITY=(r,n)->new CommunityListing(r.getObject("id",UUID.class),r.getObject("city_id",UUID.class),r.getString("name"),r.getString("category"),r.getString("area"),r.getString("address"),r.getString("source_name"),r.getString("source_url"),r.getObject("source_checked_at",LocalDate.class));
    public List<City> cities(){return db.query("SELECT * FROM cities ORDER BY name",(r,n)->new City(r.getObject("id",UUID.class),r.getString("name"),r.getString("state"),r.getString("country")));}
    public static int offset(int page,int size){if(page<0||page>10000||size<1||size>100)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid pagination");return page*size;}
    public List<PublicBusiness> discover(UUID city,String category,String q,int page,int size){
        if(q.length()>150||category.length()>80)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Search text too long");
        String cityId = java.util.Objects.toString(city, null);
        return db.query("SELECT * FROM businesses WHERE status='APPROVED' AND (? IS NULL OR city_id=?) AND (?='' OR lower(category)=lower(?)) AND (?='' OR LOCATE(LOWER(?),LOWER(CONCAT(name,' ',description,' ',category,' ',area)))>0) ORDER BY name,id LIMIT ? OFFSET ?",PUBLIC,cityId,cityId,category,category,q,q,size,offset(page,size));
    }
    public List<CommunityListing> community(UUID city,String category,String q,int page,int size){
        if(q.length()>150||category.length()>80)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Search text too long");
        return db.query("SELECT * FROM community_directory_listings WHERE active AND city_id=? AND (?='' OR lower(category)=lower(?)) AND (?='' OR LOCATE(LOWER(?),LOWER(CONCAT(name,' ',category,' ',area,' ',address)))>0) ORDER BY name,id LIMIT ? OFFSET ?",COMMUNITY,city.toString(),category,category,q,q,size,offset(page,size));
    }
    public PublicBusiness publicById(UUID id){return db.query("SELECT * FROM businesses WHERE id=? AND status='APPROVED'",PUBLIC,id.toString()).stream().findFirst().orElseThrow(BusinessService::missing);}
    public List<OwnBusiness> mine(UUID user){return db.query("SELECT * FROM businesses WHERE owner_id=? ORDER BY created_at DESC,id",OWN,user);}
    public List<OwnBusiness> pending(int page,int size){return db.query("SELECT * FROM businesses WHERE status='PENDING' ORDER BY created_at,id LIMIT ? OFFSET ?",OWN,size,offset(page,size));}
    private void cityExists(UUID city){if(Boolean.FALSE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM cities WHERE id=?)",Boolean.class,city)))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Unknown city");}
    private OwnBusiness byId(UUID id){return db.query("SELECT * FROM businesses WHERE id=?",OWN,id).stream().findFirst().orElseThrow(BusinessService::missing);}
    @Transactional public OwnBusiness submit(UUID user,BusinessController.Submit r){if(db.query("SELECT id FROM users WHERE id=? AND active FOR NO KEY UPDATE",(row,n)->row.getObject(1,UUID.class),user).isEmpty())throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Active account required");cityExists(r.cityId());UUID id=UUID.randomUUID();db.update("INSERT INTO businesses(id,owner_id,city_id,name,category,area,address,description) VALUES (?,?,?,?,?,?,?,?)",id,user,r.cityId(),r.name().strip(),r.category().strip(),r.area().strip(),r.address().strip(),Objects.requireNonNullElse(r.description(),""));return byId(id);}
    @Transactional public OwnBusiness resubmit(UUID user,UUID id,BusinessController.Submit r){cityExists(r.cityId());int updated=db.update("UPDATE businesses SET city_id=?,name=?,category=?,area=?,address=?,description=?,status='PENDING',review_note=NULL,updated_at=now() WHERE id=? AND owner_id=? AND status IN ('REJECTED','CHANGES_REQUESTED','PENDING')",r.cityId(),r.name().strip(),r.category().strip(),r.area().strip(),r.address().strip(),Objects.requireNonNullElse(r.description(),""),id,user);if(updated==0)throw new ResponseStatusException(HttpStatus.CONFLICT,"Business cannot be resubmitted");return byId(id);}
    @Transactional public OwnBusiness review(UUID actor,UUID id,BusinessController.Review r){
        if(r.decision()!=Decision.APPROVED && (r.note()==null||r.note().isBlank()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Review note required");
        int count=db.update("UPDATE businesses SET status=?,review_note=?,updated_at=now() WHERE id=? AND status='PENDING' AND owner_id<>?",r.decision().name(),r.note(),id,actor);
        if(count==0)throw new ResponseStatusException(HttpStatus.CONFLICT,"Business is not eligible for this review");
        OwnBusiness business=byId(id);
        if(r.decision()==Decision.APPROVED)db.update("INSERT INTO user_roles(user_id,role_name) VALUES (?,'BUSINESS_OWNER') ON CONFLICT DO NOTHING",business.ownerId());
        db.update("INSERT INTO audit_logs(id,actor_id,action,entity_id,details) VALUES (?,?,?,?,?)",UUID.randomUUID(),actor,"BUSINESS_VERIFICATION",id,r.decision().name());notifications.emit(business.ownerId(),"business-verification:"+UUID.randomUUID(),"BUSINESS_VERIFICATION","Business verification update","Your business application was reviewed.","BUSINESS",id);return business;
    }
    @Transactional public OwnBusiness updatePublicProfile(UUID user,UUID id,BusinessController.PublicProfile r){
        String phone=r.publicPhone()==null||r.publicPhone().isBlank()?null:r.publicPhone();
        int updated=db.update("UPDATE businesses SET public_phone=?,opening_hours=?,description=?,updated_at=now() WHERE id=? AND owner_id=? AND status='APPROVED'",phone,Objects.requireNonNullElse(r.openingHours(),"").strip(),Objects.requireNonNullElse(r.description(),"").strip(),id,user);
        if(updated==0)throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Approved business ownership required");
        db.update("INSERT INTO audit_logs(id,actor_id,action,entity_id,details) VALUES (?,?,?,?,?)",UUID.randomUUID(),user,"BUSINESS_PROFILE_UPDATE",id,"Public contact, hours or description updated");
        return byId(id);
    }
    private static ResponseStatusException missing(){return new ResponseStatusException(HttpStatus.NOT_FOUND,"Business not found");}
}
