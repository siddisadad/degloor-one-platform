package in.degloorone.platform.catalog;
import in.degloorone.platform.business.BusinessService;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.jdbc.core.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
@Service
public class CatalogService {
    private final JdbcTemplate db;
    public CatalogService(JdbcTemplate db){this.db=db;}
    public record Product(UUID id,UUID businessId,String name,String category,String description,BigDecimal price,boolean inStock,boolean published){}
    private static final RowMapper<Product> ROW=(r,n)->new Product(r.getObject("id",UUID.class),r.getObject("business_id",UUID.class),r.getString("name"),r.getString("category"),r.getString("description"),r.getBigDecimal("price"),r.getBoolean("in_stock"),r.getBoolean("published"));
    private static final String OWNERSHIP="EXISTS (SELECT 1 FROM businesses b WHERE b.id=products.business_id AND b.owner_id=? AND b.status='APPROVED')";
    public List<Product> publicProducts(UUID business,UUID city,String category,String q,int page,int size){if(q.length()>150||category.length()>80)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Search text too long");return db.query("SELECT p.* FROM products p JOIN businesses b ON p.business_id=b.id WHERE p.published AND b.status='APPROVED' AND (CAST(? AS uuid) IS NULL OR b.id=?) AND (CAST(? AS uuid) IS NULL OR b.city_id=?) AND (?='' OR lower(p.category)=lower(?)) AND (?='' OR strpos(lower(p.name||' '||p.description||' '||p.category),lower(?))>0) ORDER BY p.name,p.id LIMIT ? OFFSET ?",ROW,business,business,city,city,category,category,q,q,size,BusinessService.offset(page,size));}
    private void requireOwner(UUID user,UUID business){if(!Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM businesses WHERE id=? AND owner_id=? AND status='APPROVED')",Boolean.class,business,user)))throw forbidden();}
    public List<Product> own(UUID user,UUID business){requireOwner(user,business);return db.query("SELECT * FROM products WHERE business_id=? ORDER BY name,id",ROW,business);}
    @Transactional public Product create(UUID user,UUID business,CatalogController.ProductInput r){requireOwner(user,business);UUID id=UUID.randomUUID();db.update("INSERT INTO products(id,business_id,name,category,description,price,in_stock,published) VALUES (?,?,?,?,?,?,?,?)",id,business,r.name().strip(),r.category().strip(),Objects.requireNonNullElse(r.description(),""),r.price(),r.inStock(),r.published());return get(id);}
    @Transactional public Product update(UUID user,UUID id,CatalogController.ProductInput r){int updated=db.update("UPDATE products SET name=?,category=?,description=?,price=?,in_stock=?,published=?,updated_at=now() WHERE id=? AND "+OWNERSHIP,r.name().strip(),r.category().strip(),Objects.requireNonNullElse(r.description(),""),r.price(),r.inStock(),r.published(),id,user);if(updated==0)throw forbidden();return get(id);}
    @Transactional public void unpublish(UUID user,UUID id){int updated=db.update("UPDATE products SET published=false,updated_at=now() WHERE id=? AND "+OWNERSHIP,id,user);if(updated==0)throw forbidden();}
    private Product get(UUID id){return db.queryForObject("SELECT * FROM products WHERE id=?",ROW,id);}
    private static ResponseStatusException forbidden(){return new ResponseStatusException(HttpStatus.FORBIDDEN,"Business ownership or approval required");}
}
