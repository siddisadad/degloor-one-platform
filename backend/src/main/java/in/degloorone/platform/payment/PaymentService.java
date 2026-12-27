package in.degloorone.platform.payment;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.degloorone.platform.business.BusinessService;
import in.degloorone.platform.notifications.NotificationService;
import in.degloorone.platform.payment.PaymentController.Outcome;
import java.math.BigDecimal;
import java.security.MessageDigest;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PaymentService {
    private final JdbcTemplate db;private final PaymentSandbox sandbox;private final ObjectMapper json;private final NotificationService notifications;
    public PaymentService(JdbcTemplate db,PaymentSandbox sandbox,ObjectMapper json,NotificationService notifications){this.db=db;this.sandbox=sandbox;this.json=json;this.notifications=notifications;}
    public record PaymentSummary(UUID orderId,String method,String status,BigDecimal amount,OffsetDateTime updatedAt){}
    public record Attempt(UUID id,UUID orderId,String provider,long amountMinor,String currency,String status,OffsetDateTime createdAt){}
    public record Transaction(UUID eventId,UUID attemptId,UUID providerReference,String outcome,long amountMinor,String currency,OffsetDateTime receivedAt){}
    public record PaymentView(PaymentSummary payment,List<Attempt> attempts,List<Transaction> transactions){}
    public record Event(UUID eventId,UUID attemptId,UUID providerReference,Outcome outcome,Long amountMinor,String currency){}
    private record Locked(UUID customer,String orderStatus,String method,String status,BigDecimal amount){}
    private static final RowMapper<PaymentSummary> PAYMENT=(r,n)->new PaymentSummary(r.getObject("order_id",UUID.class),r.getString("method"),r.getString("status"),r.getBigDecimal("amount"),in.degloorone.platform.config.MysqlJdbcConfig.utc(r,"updated_at"));
    private static final RowMapper<Attempt> ATTEMPT=(r,n)->new Attempt(r.getObject("id",UUID.class),r.getObject("order_id",UUID.class),r.getString("provider"),r.getLong("amount_minor"),r.getString("currency"),r.getString("status"),in.degloorone.platform.config.MysqlJdbcConfig.utc(r,"created_at"));
    private static final RowMapper<Transaction> TX=(r,n)->new Transaction(r.getObject("event_id",UUID.class),r.getObject("attempt_id",UUID.class),r.getObject("provider_reference",UUID.class),r.getString("outcome"),r.getLong("amount_minor"),r.getString("currency"),in.degloorone.platform.config.MysqlJdbcConfig.utc(r,"received_at"));
    private static ResponseStatusException missing(){return new ResponseStatusException(HttpStatus.NOT_FOUND,"Payment or order not found");}
    private static ResponseStatusException conflict(String msg){return new ResponseStatusException(HttpStatus.CONFLICT,msg);}
    private Locked lock(UUID order){if(db.query("SELECT id FROM orders WHERE id=? FOR UPDATE",(r,n)->r.getObject(1,UUID.class),order).isEmpty())throw missing();return db.query("SELECT o.customer_id,o.status AS order_status,p.method,p.status,p.amount FROM orders o JOIN payments p ON p.order_id=o.id WHERE o.id=?",
        (r,n)->new Locked(r.getObject(1,UUID.class),r.getString(2),r.getString(3),r.getString(4),r.getBigDecimal(5)),order).stream().findFirst().orElseThrow(PaymentService::missing);}
    private Attempt attempt(UUID id){return db.query("SELECT * FROM payment_attempts WHERE id=?",ATTEMPT,id).stream().findFirst().orElseThrow(PaymentService::missing);}
    private static void own(Locked locked,UUID user){if(!locked.customer().equals(user))throw missing();}
    @Transactional public Attempt create(UUID user,UUID order){
        sandbox.requireEnabled();Locked locked=lock(order);own(locked,user);
        if(!locked.method().equals("UPI_SANDBOX")||!locked.orderStatus().equals("PLACED")||!Set.of("PENDING","FAILED").contains(locked.status()))throw conflict("Order cannot start another sandbox payment");
        var active=db.query("SELECT * FROM payment_attempts WHERE order_id=? AND status='PENDING'",ATTEMPT,order);
        if(!active.isEmpty())return active.getFirst();
        UUID id=UUID.randomUUID();
        db.update("INSERT INTO payment_attempts(id,order_id,provider,amount_minor,currency,status) VALUES (?,?,'LOCAL_SANDBOX',?,'INR','PENDING')",id,order,locked.amount().movePointRight(2).longValueExact());
        db.update("UPDATE payments SET status='PENDING',updated_at=now() WHERE order_id=?",order);
        return attempt(id);
    }
    @Transactional public PaymentView simulate(UUID user,UUID id,Outcome outcome){
        sandbox.requireEnabled();Attempt a=attempt(id);Locked locked=lock(a.orderId());own(locked,user);a=attempt(id);
        if(a.status().equals(outcome.name()))return view(a.orderId());
        if(!a.status().equals("PENDING"))throw conflict("Sandbox attempt is no longer pending");
        try{
            byte[] raw=json.writeValueAsBytes(new Event(UUID.randomUUID(),a.id(),UUID.randomUUID(),outcome,a.amountMinor(),a.currency()));
            String time=Long.toString(Instant.now().getEpochSecond());return apply(time,sandbox.sign(time,raw),raw);
        }catch(com.fasterxml.jackson.core.JsonProcessingException ex){throw new IllegalStateException(ex);}
    }
    @Transactional public PaymentView webhook(String time,String signature,byte[] raw){return apply(time,signature,raw);}
    private PaymentView apply(String time,String signature,byte[] raw){
        sandbox.verify(time,signature,raw);
        Event event;
        try{event=json.readValue(raw,Event.class);}catch(Exception e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Malformed sandbox event");}
        if(event==null||event.eventId()==null||event.attemptId()==null||event.providerReference()==null||event.outcome()==null||event.amountMinor()==null||!"INR".equals(event.currency()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Required sandbox event fields are missing");
        Attempt a=attempt(event.attemptId());Locked locked=lock(a.orderId());a=attempt(a.id());
        String hash;
        try{hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw));}catch(Exception e){throw new IllegalStateException(e);}
        var hashes=db.query("SELECT payload_hash FROM payment_transactions WHERE event_id=?",(r,n)->r.getString(1),event.eventId());
        if(!hashes.isEmpty()){
            if(!hash.equals(hashes.getFirst()))throw conflict("Event ID was already used for different content");
            return view(a.orderId());
        }
        if(event.amountMinor()!=a.amountMinor()||locked.amount().movePointRight(2).longValueExact()!=a.amountMinor())throw conflict("Payment amount does not match order");
        if(!locked.method().equals("UPI_SANDBOX")||!locked.orderStatus().equals("PLACED")||!locked.status().equals("PENDING")||!a.status().equals("PENDING"))
            throw conflict("Payment attempt is not eligible for this event");
        try { db.update("INSERT INTO payment_transactions(event_id,attempt_id,provider_reference,outcome,amount_minor,currency,payload_hash) VALUES (?,?,?,?,?,?,?)",event.eventId(),a.id(),event.providerReference(),event.outcome().name(),event.amountMinor(),event.currency(),hash); } catch(org.springframework.dao.DuplicateKeyException e){throw conflict("Event or provider reference already recorded");}
        db.update("UPDATE payment_attempts SET status=?,updated_at=now() WHERE id=?",event.outcome().name(),a.id());
        db.update("UPDATE payments SET status=?,collected_at=CASE WHEN ?='SUCCESS' THEN now() ELSE NULL END,updated_at=now() WHERE order_id=?",event.outcome().name(),event.outcome().name(),a.orderId());
        notifications.emit(locked.customer(),"payment:"+event.eventId(),"PAYMENT_"+event.outcome(),"Sandbox payment update","Your local sandbox payment was "+event.outcome().name().toLowerCase(Locale.ROOT)+".","ORDER",a.orderId());
        return view(a.orderId());
    }
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ) public PaymentView customer(UUID user,UUID order){
        if(!Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM orders WHERE id=? AND customer_id=?)",Boolean.class,order,user)))throw missing();
        return view(order);
    }
    public PaymentView view(UUID order){
        var payment=db.query("SELECT * FROM payments WHERE order_id=?",PAYMENT,order).stream().findFirst().orElseThrow(PaymentService::missing);
        return new PaymentView(payment,db.query("SELECT * FROM payment_attempts WHERE order_id=? ORDER BY created_at DESC,id",ATTEMPT,order),
            db.query("SELECT t.* FROM payment_transactions t JOIN payment_attempts a ON a.id=t.attempt_id WHERE a.order_id=? ORDER BY t.received_at,t.event_id",TX,order));
    }
    public List<PaymentSummary> list(String status,int page,int size){
        if(!Set.of("","PENDING","SUCCESS","FAILED","COLLECTED","CANCELLED").contains(status))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Unknown payment status");
        return db.query("SELECT * FROM payments WHERE (?='' OR status=?) ORDER BY updated_at DESC,order_id LIMIT ? OFFSET ?",PAYMENT,status,status,size,BusinessService.offset(page,size));
    }
}
