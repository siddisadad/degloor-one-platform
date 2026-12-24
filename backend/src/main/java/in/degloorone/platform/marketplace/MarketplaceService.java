package in.degloorone.platform.marketplace;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.degloorone.platform.business.BusinessService;
import in.degloorone.platform.marketplace.MarketplaceController.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.ResultSet;
import java.sql.SQLException;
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
public class MarketplaceService {
    private final JdbcTemplate db;
    private final ObjectMapper json;
    public MarketplaceService(JdbcTemplate db,ObjectMapper json) { this.db=db;this.json=json; }

    public record CartItem(UUID id,UUID productId,UUID businessId,String businessName,String name,String variantLabel,
                           BigDecimal unitPrice,int quantity,boolean available) {}
    public record Cart(List<CartItem> items,BigDecimal subtotal,String quote,boolean checkoutReady) {}
    public record OrderSummary(UUID id,UUID businessId,String businessName, String customerName,String fulfillment,
                               String status,BigDecimal subtotal,String paymentMethod,String paymentStatus,OffsetDateTime createdAt) {}
    public record OrderItem(UUID productId,String name,String variantLabel,BigDecimal unitPrice,int quantity) {}
    public record History(String status,OffsetDateTime at) {}
    public record Order(OrderSummary summary,JsonNode deliveryAddress,List<OrderItem> items,List<History> history) {}
    private record Product(UUID id,UUID businessId,UUID cityId,String businessName,String name,String variantLabel,
                           BigDecimal price,boolean published,boolean inStock,Integer quantity,boolean approved) {
        boolean canBuy(int count) { return published&&inStock&&approved&&(quantity==null||quantity>=count); }
    }
    private record Line(UUID id,Product product,int quantity) {}
    private record LockedOrder(UUID customer,UUID business,String status,String fulfillment,String fingerprint) {}
    private static final BigDecimal ZERO=new BigDecimal("0.00");
    private static final String PRODUCT_COLUMNS="p.*, b.name AS business_name,b.city_id,b.status AS business_status";
    private static Product product(ResultSet r)throws SQLException {
        return new Product(r.getObject("id",UUID.class),r.getObject("business_id",UUID.class),r.getObject("city_id",UUID.class),
            r.getString("business_name"),r.getString("name"),r.getString("variant_label"),r.getBigDecimal("price"),
            r.getBoolean("published"),r.getBoolean("in_stock"),(Integer)r.getObject("stock_quantity"),"APPROVED".equals(r.getString("business_status")));
    }
    private static final String SUMMARY_SQL="SELECT o.*,pay.method AS payment_method,pay.status AS payment_status FROM orders o JOIN payments pay ON pay.order_id=o.id ";
    private static final RowMapper<OrderSummary> SUMMARY=(r,n)->new OrderSummary(r.getObject("id",UUID.class),
        r.getObject("business_id",UUID.class),r.getString("business_name"),r.getString("customer_name"),r.getString("fulfillment"),
        r.getString("status"),r.getBigDecimal("subtotal"),r.getString("payment_method"),r.getString("payment_status"),r.getObject("created_at",OffsetDateTime.class));
    private static ResponseStatusException error(HttpStatus status,String message){return new ResponseStatusException(status,message);}
    private static ResponseStatusException conflict(String message){return error(HttpStatus.CONFLICT,message);}
    private static ResponseStatusException missing(){return error(HttpStatus.NOT_FOUND,"Item or order not found");}
    private void lockUser(UUID user){db.queryForObject("SELECT id FROM users WHERE id=? AND active FOR UPDATE",UUID.class,user);}
    private void requireOwner(UUID user,UUID business){
        if(!Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM businesses WHERE id=? AND owner_id=? AND status='APPROVED')",Boolean.class,business,user)))
            throw error(HttpStatus.FORBIDDEN,"Approved business ownership required");
    }
    private Product getProduct(UUID id){
        return db.query("SELECT "+PRODUCT_COLUMNS+" FROM products p JOIN businesses b ON b.id=p.business_id WHERE p.id=?",
            (r,n)->product(r),id).stream().findFirst().orElseThrow(MarketplaceService::missing);
    }
    private List<Line> lines(UUID user,boolean lock){
        // Sort by product ID before locking, so simultaneous checkouts/restocks acquire inventory locks consistently.
        return db.query("SELECT "+PRODUCT_COLUMNS+",ci.id AS item_id,ci.quantity AS item_quantity FROM cart_items ci JOIN products p ON p.id=ci.product_id JOIN businesses b ON b.id=p.business_id WHERE ci.user_id=? ORDER BY p.id"+(lock?" FOR UPDATE OF p":""),
            (r,n)->new Line(r.getObject("item_id",UUID.class),product(r),r.getInt("item_quantity")),user);
    }
    private static String digest(String value){
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}
        catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    private static Cart view(List<Line> lines){
        List<CartItem> items=lines.stream().map(l->new CartItem(l.id(),l.product().id(),l.product().businessId(),l.product().businessName(),
            l.product().name(),l.product().variantLabel(),l.product().price(),l.quantity(),l.product().canBuy(l.quantity()))).toList();
        BigDecimal subtotal=items.stream().map(i->i.unitPrice().multiply(BigDecimal.valueOf(i.quantity()))).reduce(ZERO,BigDecimal::add);
        String quote=digest(items.stream().map(i->i.id()+":"+i.productId()+":"+i.quantity()+":"+i.unitPrice().toPlainString()+":"+i.name().length()+":"+i.name()+":"+i.variantLabel().length()+":"+i.variantLabel()).reduce("",(a,b)->a+"|"+b));
        boolean ready=!items.isEmpty()&&items.stream().allMatch(CartItem::available)&&items.stream().map(CartItem::businessId).distinct().count()==1;
        return new Cart(items,subtotal,quote,ready);
    }
    public Cart cart(UUID user){return view(lines(user,false));}

    @Transactional public Cart add(UUID user,AddItem input){
        lockUser(user);
        Product p=getProduct(input.productId());
        if(!p.approved()||!p.published())throw missing();
        List<Line> current=lines(user,false);
        if(current.stream().anyMatch(l->!l.product().businessId().equals(p.businessId())))
            throw conflict("Your cart contains another business. Remove those items before adding this product.");
        Optional<Line> existing=current.stream().filter(l->l.product().id().equals(p.id())).findFirst();
        int quantity=input.quantity()+existing.map(Line::quantity).orElse(0);
        if(quantity>99||!p.canBuy(quantity))throw conflict("Requested quantity is unavailable");
        if(existing.isEmpty()&&current.size()>=50)throw conflict("Cart can contain at most 50 different products");
        db.update("INSERT INTO carts(user_id) VALUES (?) ON CONFLICT DO NOTHING",user);
        if(existing.isPresent())db.update("UPDATE cart_items SET quantity=? WHERE id=? AND user_id=?",quantity,existing.get().id(),user);
        else db.update("INSERT INTO cart_items(id,user_id,product_id,quantity) VALUES (?,?,?,?)",UUID.randomUUID(),user,p.id(),quantity);
        db.update("UPDATE carts SET updated_at=now() WHERE user_id=?",user);
        return cart(user);
    }
    @Transactional public Cart change(UUID user,UUID id,int quantity){
        lockUser(user);
        Line item=lines(user,false).stream().filter(l->l.id().equals(id)).findFirst().orElseThrow(MarketplaceService::missing);
        if(!item.product().canBuy(quantity))throw conflict("Requested quantity is unavailable");
        db.update("UPDATE cart_items SET quantity=? WHERE id=? AND user_id=?",quantity,id,user);
        db.update("UPDATE carts SET updated_at=now() WHERE user_id=?",user);
        return cart(user);
    }
    @Transactional public void remove(UUID user,UUID id){
        lockUser(user);
        if(db.update("DELETE FROM cart_items WHERE id=? AND user_id=?",id,user)==0)throw missing();
        db.update("UPDATE carts SET updated_at=now() WHERE user_id=?",user);
    }

    @Transactional public Order checkout(UUID user,Checkout input){
        lockUser(user);
        String fingerprint=digest(input.fulfillment()+":"+input.addressId()+":"+input.quote());
        List<UUID> previous=db.query("SELECT id FROM orders WHERE customer_id=? AND idempotency_key=?",(r,n)->r.getObject(1,UUID.class),user,input.idempotencyKey());
        if(!previous.isEmpty()){
            UUID id=previous.getFirst();
            String saved=db.queryForObject("SELECT request_fingerprint FROM orders WHERE id=?",String.class,id);
            if(!fingerprint.equals(saved))throw conflict("Idempotency key already used for different checkout details");
            return detail(id);
        }
        List<Line> lines=lines(user,true);
        Cart cart=view(lines);
        if(!cart.checkoutReady())throw conflict("Cart is empty or contains unavailable products");
        if(!cart.quote().equals(input.quote()))throw conflict("Prices or cart quantities changed. Review your cart and try again.");
        Product first=lines.getFirst().product();
        String address=null;
        if(input.fulfillment()==Fulfillment.DELIVERY){
            if(input.addressId()==null)throw error(HttpStatus.BAD_REQUEST,"Select a saved delivery address");
            List<String> snapshots=db.query("SELECT jsonb_build_object('recipientName',recipient_name,'phone',phone,'line1',line1,'line2',line2,'area',area,'postalCode',postal_code,'cityId',city_id)::text FROM addresses WHERE id=? AND user_id=? AND city_id=?",
                (r,n)->r.getString(1),input.addressId(),user,first.cityId());
            if(snapshots.isEmpty())throw error(HttpStatus.BAD_REQUEST,"Select your own address in the business city");
            address=snapshots.getFirst();
        }else if(input.addressId()!=null)throw error(HttpStatus.BAD_REQUEST,"Pickup does not require a delivery address");
        UUID order=UUID.randomUUID();
        String customer=db.queryForObject("SELECT display_name FROM users WHERE id=?",String.class,user);
        db.update("INSERT INTO orders(id,customer_id,business_id,business_name,customer_name,fulfillment,address_snapshot,subtotal,status,idempotency_key,request_fingerprint) VALUES (?,?,?,?,?,?,CAST(? AS jsonb),?,'PLACED',?,?)",
            order,user,first.businessId(),first.businessName(),customer,input.fulfillment().name(),address,cart.subtotal(),input.idempotencyKey(),fingerprint);
        for(Line line:lines){
            Product product=line.product();boolean tracked=product.quantity()!=null;
            if(tracked){
                int changed=db.update("UPDATE products SET stock_quantity=stock_quantity-?,in_stock=(stock_quantity-?>0),updated_at=now() WHERE id=? AND stock_quantity>=?",line.quantity(),line.quantity(),product.id(),line.quantity());
                if(changed!=1)throw conflict("Stock changed; review your cart");
            }
            db.update("INSERT INTO order_items(id,order_id,product_id,product_name,variant_label,unit_price,quantity,reserved_stock) VALUES (?,?,?,?,?,?,?,?)",
                UUID.randomUUID(),order,product.id(),product.name(),product.variantLabel(),product.price(),line.quantity(),tracked);
        }
        db.update("INSERT INTO payments(order_id,method,status,amount) VALUES (?,?,'PENDING',?)",
            order,input.fulfillment()==Fulfillment.DELIVERY?"CASH_ON_DELIVERY":"CASH_ON_PICKUP",cart.subtotal());
        history(order,user,Status.PLACED);
        db.update("DELETE FROM cart_items WHERE user_id=?",user);
        db.update("UPDATE carts SET updated_at=now() WHERE user_id=?",user);
        return detail(order);
    }
    public List<OrderSummary> customerOrders(UUID user,int page,int size){return db.query(SUMMARY_SQL+"WHERE o.customer_id=? ORDER BY o.created_at DESC,o.id LIMIT ? OFFSET ?",SUMMARY,user,size,BusinessService.offset(page,size));}
    public List<OrderSummary> businessOrders(UUID user,UUID business,int page,int size){requireOwner(user,business);return db.query(SUMMARY_SQL+"WHERE o.business_id=? ORDER BY o.created_at DESC,o.id LIMIT ? OFFSET ?",SUMMARY,business,size,BusinessService.offset(page,size));}
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ) public Order customerOrder(UUID user,UUID id){
        assertAccess("customer_id",user,id);return detail(id);
    }
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ) public Order businessOrder(UUID user,UUID business,UUID id){
        requireOwner(user,business);assertAccess("business_id",business,id);return detail(id);
    }
    private void assertAccess(String column,UUID actor,UUID id){
        if(!Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM orders WHERE id=? AND "+column+"=?)",Boolean.class,id,actor)))throw missing();
    }
    private Order detail(UUID id){
        OrderSummary summary=db.query(SUMMARY_SQL+"WHERE o.id=?",SUMMARY,id).stream().findFirst().orElseThrow(MarketplaceService::missing);
        String snapshot=db.queryForObject("SELECT address_snapshot::text FROM orders WHERE id=?",String.class,id);
        JsonNode address=null;
        try{if(snapshot!=null)address=json.readTree(snapshot);}catch(Exception e){throw new IllegalStateException("Invalid persisted address",e);}
        List<OrderItem> items=db.query("SELECT * FROM order_items WHERE order_id=? ORDER BY product_name,product_id",(r,n)->new OrderItem(r.getObject("product_id",UUID.class),r.getString("product_name"),r.getString("variant_label"),r.getBigDecimal("unit_price"),r.getInt("quantity")),id);
        List<History> history=db.query("SELECT status,created_at FROM order_status_history WHERE order_id=? ORDER BY created_at,id",(r,n)->new History(r.getString(1),r.getObject(2,OffsetDateTime.class)),id);
        return new Order(summary,address,items,history);
    }
    private LockedOrder lockOrder(UUID id){
        return db.query("SELECT customer_id,business_id,status,fulfillment,request_fingerprint FROM orders WHERE id=? FOR UPDATE",
            (r,n)->new LockedOrder(r.getObject(1,UUID.class),r.getObject(2,UUID.class),r.getString(3),r.getString(4),r.getString(5)),id).stream().findFirst().orElseThrow(MarketplaceService::missing);
    }
    @Transactional public Order cancel(UUID user,UUID id){
        LockedOrder order=lockOrder(id);
        if(!order.customer().equals(user))throw missing();
        if(order.status().equals("CANCELLED"))return detail(id);
        if(!order.status().equals("PLACED"))throw conflict("Customers can cancel only before the business accepts the order");
        apply(id,user,Status.CANCELLED);return detail(id);
    }
    @Transactional public Order transition(UUID user,UUID business,UUID id,Transition input){
        requireOwner(user,business);LockedOrder order=lockOrder(id);
        if(!order.business().equals(business))throw missing();
        Status current=Status.valueOf(order.status());
        if(input.cashCollected()!=(input.status()==Status.COMPLETED))throw error(HttpStatus.BAD_REQUEST,"Explicit cash collection confirmation is required only when completing an order");
        if(current==input.status())return detail(id);
        if(!allowed(current,input.status(),Fulfillment.valueOf(order.fulfillment())))throw conflict("Order status transition is not allowed");
        apply(id,user,input.status());return detail(id);
    }
    static boolean allowed(Status from,Status to,Fulfillment fulfillment){
        return switch(from){
            case PLACED -> to==Status.ACCEPTED||to==Status.CANCELLED;
            case ACCEPTED -> to==Status.PREPARING||to==Status.CANCELLED;
            case PREPARING -> to==Status.READY||to==Status.CANCELLED;
            case READY -> to==Status.CANCELLED||(fulfillment==Fulfillment.DELIVERY?to==Status.OUT_FOR_DELIVERY:to==Status.COMPLETED);
            case OUT_FOR_DELIVERY -> to==Status.COMPLETED;
            default -> false;
        };
    }
    private void apply(UUID id,UUID actor,Status status){
        if(status==Status.CANCELLED){
            // Restore exactly the stock reserved at checkout, once, in the same transaction.
            List<Map.Entry<UUID,Integer>> reserved=db.query("SELECT product_id,quantity FROM order_items WHERE order_id=? AND reserved_stock ORDER BY product_id",(r,n)->Map.entry(r.getObject(1,UUID.class),r.getInt(2)),id);
            for(var entry:reserved){
                if(db.update("UPDATE products SET stock_quantity=stock_quantity+?,in_stock=true,updated_at=now() WHERE id=? AND stock_quantity IS NOT NULL",entry.getValue(),entry.getKey())!=1)
                    throw conflict("Reserved stock could not be restored");
            }
            db.update("UPDATE payments SET status='CANCELLED',updated_at=now() WHERE order_id=? AND status='PENDING'",id);
        }else if(status==Status.COMPLETED){
            db.update("UPDATE payments SET status='COLLECTED',collected_at=now(),updated_at=now() WHERE order_id=? AND status='PENDING'",id);
        }
        db.update("UPDATE orders SET status=?,updated_at=now() WHERE id=?",status.name(),id);
        history(id,actor,status);
    }
    private void history(UUID id,UUID actor,Status status){
        db.update("INSERT INTO order_status_history(id,order_id,actor_id,status) VALUES (?,?,?,?)",UUID.randomUUID(),id,actor,status.name());
    }
}
