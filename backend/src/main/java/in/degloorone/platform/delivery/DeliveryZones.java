package in.degloorone.platform.delivery;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class DeliveryZones {
    private final JdbcTemplate db;
    public DeliveryZones(JdbcTemplate db){this.db=db;}
    public record Zone(UUID id,UUID cityId,String cityName,String postalCode,String name,BigDecimal fee,boolean active){}
    public record Options(boolean platformAvailable,BigDecimal platformFee,String zoneName){}
    private static final RowMapper<Zone> ROW=(r,n)->new Zone(r.getObject("id",UUID.class),r.getObject("city_id",UUID.class),r.getString("city_name"),r.getString("postal_code"),r.getString("name"),r.getBigDecimal("fee"),r.getBoolean("active"));
    private static final String SELECT="SELECT z.*,c.name AS city_name FROM delivery_zones z JOIN cities c ON c.id=z.city_id ";
    public List<Zone> list(){return db.query(SELECT+"ORDER BY c.name,z.postal_code",ROW);}
    public Options options(UUID user,UUID addressId){
        if(!Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM addresses WHERE id=? AND user_id=?)",Boolean.class,addressId,user)))throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Address not found");
        var zone=db.query(SELECT+"JOIN addresses a ON a.city_id=z.city_id AND a.postal_code=z.postal_code WHERE a.id=? AND a.user_id=? AND z.active",ROW,addressId,user);
        return zone.isEmpty()?new Options(false,null,null):new Options(true,zone.getFirst().fee(),zone.getFirst().name());
    }
    public Zone require(UUID city,String pin){
        return db.query(SELECT+"WHERE z.city_id=? AND z.postal_code=? AND z.active FOR SHARE OF z",ROW,city,pin).stream().findFirst()
            .orElseThrow(()->new ResponseStatusException(HttpStatus.CONFLICT,"Platform delivery is not available for this PIN code"));
    }
    @Transactional public Zone save(UUID actor,UUID city,String pin,DeliveryController.ZoneInput body){
        if(!pin.matches("[1-9][0-9]{5}")||!Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM cities WHERE id=?)",Boolean.class,city)))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid city or PIN code");
        db.update("INSERT INTO delivery_zones(id,city_id,postal_code,name,fee,active) VALUES (?,?,?,?,?,?) ON CONFLICT(city_id,postal_code) DO UPDATE SET name=excluded.name,fee=excluded.fee,active=excluded.active,updated_at=now()",UUID.randomUUID(),city,pin,body.name().strip(),body.fee(),body.active());
        Zone zone=db.queryForObject(SELECT+"WHERE z.city_id=? AND z.postal_code=?",ROW,city,pin);
        db.update("INSERT INTO audit_logs(id,actor_id,action,entity_id,details) VALUES (?,?,?,?,?)",UUID.randomUUID(),actor,"DELIVERY_ZONE_SAVE",zone.id(),"PIN "+pin+" fee "+zone.fee()+" active "+zone.active());return zone;
    }
}
