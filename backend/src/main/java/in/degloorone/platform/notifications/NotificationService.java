package in.degloorone.platform.notifications;

import in.degloorone.platform.business.BusinessService;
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
public class NotificationService {
    private final JdbcTemplate db;
    public NotificationService(JdbcTemplate db){this.db=db;}
    public record Item(UUID id,String eventType,String title,String message,String entityType,UUID entityId,OffsetDateTime createdAt,OffsetDateTime readAt){}
    public record Inbox(List<Item> items,long unreadCount){}
    public record Preference(boolean inAppEnabled){}
    private static final RowMapper<Item> ROW=(r,n)->new Item(r.getObject("id",UUID.class),r.getString("event_type"),r.getString("title"),r.getString("message"),r.getString("entity_type"),r.getObject("entity_id",UUID.class),in.degloorone.platform.config.MysqlJdbcConfig.utc(r,"created_at"),in.degloorone.platform.config.MysqlJdbcConfig.utc(r,"read_at"));
    // Called inside the caller's transaction. Static event text only; no user-entered private content.
    public void emit(UUID recipient,String eventKey,String type,String title,String message,String entityType,UUID entityId){
        if(recipient==null)return;
        db.update("INSERT INTO notifications(id,user_id,event_key,event_type,title,message,entity_type,entity_id) SELECT ?,?,?,?,?,?,?,? WHERE COALESCE((SELECT in_app_enabled FROM notification_preferences WHERE user_id=?),true) ON DUPLICATE KEY UPDATE notifications.event_key=notifications.event_key",
            UUID.randomUUID(),recipient,eventKey,type,title,message,entityType,entityId,recipient);
    }
    public void order(UUID order,String status){
        db.query("SELECT o.customer_id,b.owner_id FROM orders o JOIN businesses b ON b.id=o.business_id WHERE o.id=?",r->{
            String key="order:"+order+":"+status,type="ORDER_"+status;
            emit(r.getObject(1,UUID.class),key,type,"Order update","Order status: "+status.replace('_',' ').toLowerCase(Locale.ROOT)+".","ORDER",order);
            emit(r.getObject(2,UUID.class),key,type,"Business order update","Order status: "+status.replace('_',' ').toLowerCase(Locale.ROOT)+".","ORDER",order);
        },order);
    }
    public void delivery(UUID id,UUID event,String status,UUID partner){
        db.query("SELECT o.customer_id FROM deliveries d JOIN orders o ON o.id=d.order_id WHERE d.id=?",r->{
            String key="delivery:"+event,type="DELIVERY_"+status;
            emit(r.getObject(1,UUID.class),key,type,"Delivery update","Delivery status: "+status.replace('_',' ').toLowerCase(Locale.ROOT)+".","DELIVERY",id);
            if("ASSIGNED".equals(status))emit(partner,key,type,"New delivery assignment","A delivery assignment is available in your workspace.","DELIVERY",id);
        },id);
    }
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ) public Inbox inbox(UUID user,boolean unread,int page,int size){
        long count=db.queryForObject("SELECT count(*) FROM notifications WHERE user_id=? AND read_at IS NULL",Long.class,user);
        return new Inbox(db.query("SELECT * FROM notifications WHERE user_id=? AND (NOT ? OR read_at IS NULL) ORDER BY created_at DESC,id LIMIT ? OFFSET ?",ROW,user,unread,size,BusinessService.offset(page,size)),count);
    }
    @Transactional public Item read(UUID user,UUID id){
        if(db.update("UPDATE notifications SET read_at=COALESCE(read_at,now()) WHERE id=? AND user_id=?",id,user)!=1)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Notification not found");
        return db.queryForObject("SELECT * FROM notifications WHERE id=? AND user_id=?",ROW,id,user);
    }
    @Transactional public void readAll(UUID user){db.update("UPDATE notifications SET read_at=now() WHERE user_id=? AND read_at IS NULL",user);}
    public Preference preference(UUID user){return new Preference(db.queryForObject("SELECT COALESCE((SELECT in_app_enabled FROM notification_preferences WHERE user_id=?),true)",Boolean.class,user));}
    @Transactional public Preference preference(UUID user,boolean enabled){
        db.update("INSERT INTO notification_preferences(user_id,in_app_enabled) VALUES (?,?) ON DUPLICATE KEY UPDATE in_app_enabled=VALUES(in_app_enabled)",user,enabled);return preference(user);
    }
}
