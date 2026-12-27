package in.degloorone.platform.catalog;
import in.degloorone.platform.business.BusinessService;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.jdbc.core.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
@Service
public class CatalogService {
    private final JdbcTemplate db;
    public CatalogService(JdbcTemplate db){this.db=db;}
    public record Product(UUID id,UUID businessId,String name,String category,String description,BigDecimal price,boolean inStock,boolean published,String sku,String variantLabel,Integer stockQuantity,String variantGroup,boolean hasImage){}
    private static final RowMapper<Product> ROW=(r,n)->new Product(r.getObject("id",UUID.class),r.getObject("business_id",UUID.class),r.getString("name"),r.getString("category"),r.getString("description"),r.getBigDecimal("price"),r.getBoolean("in_stock"),r.getBoolean("published"),r.getString("sku"),r.getString("variant_label"),(Integer)r.getObject("stock_quantity"),r.getString("variant_group"),r.getBoolean("has_image"));
    private static final RowMapper<Product> PUBLIC=(r,n)->new Product(r.getObject("id",UUID.class),r.getObject("business_id",UUID.class),r.getString("name"),r.getString("category"),r.getString("description"),r.getBigDecimal("price"),r.getBoolean("in_stock"),r.getBoolean("published"),null,r.getString("variant_label"),null,r.getString("variant_group"),r.getBoolean("has_image"));
    private static final String SELECT="SELECT p.*, EXISTS(SELECT 1 FROM product_images i WHERE i.product_id=p.id) AS has_image FROM products p ";
    private static final String OWNERSHIP="EXISTS (SELECT 1 FROM businesses b WHERE b.id=products.business_id AND b.owner_id=? AND b.status='APPROVED')";
    public List<Product> publicProducts(UUID business,UUID city,String category,String q,int page,int size){if(q.length()>150||category.length()>80)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Search text too long");
        String businessId = java.util.Objects.toString(business, null);
        String cityId = java.util.Objects.toString(city, null);
        return db.query(SELECT+"JOIN businesses b ON p.business_id=b.id WHERE p.published AND b.status='APPROVED' AND (? IS NULL OR b.id=?) AND (? IS NULL OR b.city_id=?) AND (?='' OR lower(p.category)=lower(?)) AND (?='' OR LOCATE(LOWER(?),LOWER(CONCAT(p.name,' ',p.description,' ',p.category,' ',COALESCE(p.variant_label,''),' ',COALESCE(p.variant_group,''))))>0) ORDER BY p.name,p.id LIMIT ? OFFSET ?",PUBLIC,businessId,businessId,cityId,cityId,category,category,q,q,size,BusinessService.offset(page,size));}
    private void requireOwner(UUID user,UUID business){if(!Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM businesses WHERE id=? AND owner_id=? AND status='APPROVED')",Boolean.class,business,user)))throw forbidden();}
    public List<Product> own(UUID user,UUID business){requireOwner(user,business);return db.query(SELECT+"WHERE p.business_id=? ORDER BY p.name,p.id",ROW,business);}
    @Transactional public Product create(UUID user,UUID business,CatalogController.ProductInput r){
        requireOwner(user,business);validateGroup(r);UUID id=UUID.randomUUID();
        try{db.update("INSERT INTO products(id,business_id,name,category,description,price,in_stock,published,sku,variant_label,stock_quantity,variant_group) VALUES (?,?,?,?,?,?,?,?,?,?,?,?)",id,business,r.name().strip(),r.category().strip(),Objects.requireNonNullElse(r.description(),""),r.price(),available(r),r.published(),sku(r.sku()),Objects.requireNonNullElse(r.variantLabel(),"").strip(),r.stockQuantity(),group(r));}
        catch(DuplicateKeyException e){throw duplicateSku();}
        return get(id);
    }
    @Transactional public Product update(UUID user,UUID id,CatalogController.ProductInput r){
        validateGroup(r);
        // Serialize quantity model changes with checkout/restock. Reserve headroom for possible cancellations.
        var existing=db.query("SELECT stock_quantity FROM products WHERE id=? AND "+OWNERSHIP+" FOR UPDATE",
            (row,n)->Optional.ofNullable((Integer)row.getObject(1)),id,user);
        if(existing.isEmpty())throw forbidden();
        long reserved=db.queryForObject("SELECT COALESCE(sum(i.quantity),0) FROM order_items i JOIN orders o ON o.id=i.order_id WHERE i.product_id=? AND i.reserved_stock AND o.status NOT IN ('COMPLETED','CANCELLED')",Long.class,id);
        if(reserved>0&&(r.stockQuantity()==null||r.stockQuantity()+reserved>1000000))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Keep tracked stock and allow room for outstanding order reservations");
        try{int updated=db.update("UPDATE products SET name=?,category=?,description=?,price=?,in_stock=?,published=?,sku=?,variant_label=?,stock_quantity=?,variant_group=?,updated_at=now() WHERE id=? AND "+OWNERSHIP,r.name().strip(),r.category().strip(),Objects.requireNonNullElse(r.description(),""),r.price(),available(r),r.published(),sku(r.sku()),Objects.requireNonNullElse(r.variantLabel(),"").strip(),r.stockQuantity(),group(r),id,user);if(updated==0)throw forbidden();}
        catch(DuplicateKeyException e){throw duplicateSku();}
        return get(id);
    }
    private static String sku(String value){return value==null||value.isBlank()?null:value.strip();}
    private static String group(CatalogController.ProductInput r){return Objects.requireNonNullElse(r.variantGroup(),"").strip();}
    private static void validateGroup(CatalogController.ProductInput r){
        if(!group(r).isEmpty()&&(r.variantLabel()==null||r.variantLabel().isBlank()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"A grouped variant requires a variant label");
    }
    private static boolean available(CatalogController.ProductInput input){return input.stockQuantity()==null?input.inStock():input.stockQuantity()>0;}
    private static ResponseStatusException duplicateSku(){return new ResponseStatusException(HttpStatus.CONFLICT,"SKU or variant label already exists for this business/group");}
    @Transactional public void unpublish(UUID user,UUID id){int updated=db.update("UPDATE products SET published=false,updated_at=now() WHERE id=? AND "+OWNERSHIP,id,user);if(updated==0)throw forbidden();}
    private Product get(UUID id){return db.queryForObject(SELECT+"WHERE p.id=?",ROW,id);}
    private static ResponseStatusException forbidden(){return new ResponseStatusException(HttpStatus.FORBIDDEN,"Business ownership or approval required");}
}
