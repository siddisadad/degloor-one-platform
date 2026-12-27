package in.degloorone.platform.growth;

import java.math.*;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SalesAnalytics {
    private final JdbcTemplate db;
    private final GrowthService growth;
    private static final ZoneId IST=ZoneId.of("Asia/Kolkata");
    private static final BigDecimal ZERO=new BigDecimal("0.00");
    private static final String COHORT="WITH cohort AS (SELECT o.*,p.status payment_status,p.amount payment_amount FROM orders o JOIN payments p ON p.order_id=o.id WHERE o.created_at>=? AND o.created_at<? AND (? IS NULL OR o.business_id=?)) ";
    private static final String PAID="status='COMPLETED' AND payment_status IN ('COLLECTED','SUCCESS')";
    public SalesAnalytics(JdbcTemplate db,GrowthService growth){this.db=db;this.growth=growth;}
    public record Range(LocalDate from,LocalDate to){}
    public record Metrics(long orders,long completedPaid,long cancelled,long openOrders,long distinctBuyers,long repeatBuyers,
        BigDecimal grossMerchandise,BigDecimal discounts,BigDecimal netMerchandise,BigDecimal deliveryFees,BigDecimal recordedCash,BigDecimal simulatedUpi,BigDecimal averageNet){}
    public record Day(LocalDate date,long orders,long completedPaid,BigDecimal netMerchandise,BigDecimal recordedCash,BigDecimal simulatedUpi){}
    public record Product(UUID productId,String name,String variantLabel,long units,long orders,BigDecimal grossMerchandise){}
    public record Campaign(UUID offerId,String title,long orders,BigDecimal discounts,BigDecimal netMerchandise){}
    public record Business(UUID businessId,String name,long completedPaid,BigDecimal netMerchandise,BigDecimal recordedCash,BigDecimal simulatedUpi){}
    public record Dashboard(Range range,Metrics metrics,List<Day> daily,List<Product> products,List<Campaign> campaigns,List<Business> businesses){}
    private static ResponseStatusException bad(String message){return new ResponseStatusException(HttpStatus.BAD_REQUEST,message);}
    static Range range(LocalDate from,LocalDate to){
        LocalDate today=LocalDate.now(IST);
        if(from==null&&to==null)return new Range(today.minusDays(29),today);
        if(from==null||to==null||from.isAfter(to)||to.isAfter(today)||from.plusDays(89).isBefore(to))throw bad("Choose an inclusive date range of 1–90 days ending no later than today (IST)");
        return new Range(from,to);
    }
    private static Object[] args(UUID business,Range r){return new Object[]{r.from().atStartOfDay(IST).toOffsetDateTime(),r.to().plusDays(1).atStartOfDay(IST).toOffsetDateTime(),business,business};}
    private static String sum(String expression){return "COALESCE(SUM(CASE WHEN "+PAID+" THEN "+expression+" ELSE 0 END),0)";}
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Dashboard owner(UUID user,UUID business,LocalDate from,LocalDate to){growth.requireOwner(user,business);return dashboard(business,range(from,to));}
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Dashboard admin(LocalDate from,LocalDate to){return dashboard(null,range(from,to));}
    private Dashboard dashboard(UUID business,Range range){
        Object[] args=args(business,range);
        Metrics metrics=db.queryForObject(COHORT+
            ", buyers AS (SELECT customer_id,count(*) frequency FROM cohort WHERE "+PAID+" GROUP BY customer_id) "+
            "SELECT count(*) AS orders,COUNT(CASE WHEN "+PAID+" THEN 1 END) AS completed,COUNT(CASE WHEN status='CANCELLED' THEN 1 END) AS cancelled,COUNT(CASE WHEN status NOT IN ('COMPLETED','CANCELLED') THEN 1 END) AS open_orders,"+
            "(SELECT count(*) FROM buyers) distinct_buyers,(SELECT count(*) FROM buyers WHERE frequency>=2) repeat_buyers,"+sum("subtotal")+" gross,"+sum("discount_amount")+" discounts,"+sum("subtotal-discount_amount")+" net,"+sum("delivery_fee")+" fees,"+
            "COALESCE(SUM(CASE WHEN status='COMPLETED' AND payment_status='COLLECTED' THEN payment_amount ELSE 0 END),0) cash,COALESCE(SUM(CASE WHEN status='COMPLETED' AND payment_status='SUCCESS' THEN payment_amount ELSE 0 END),0) simulated FROM cohort",
            (r,n)->{long completed=r.getLong("completed");BigDecimal net=r.getBigDecimal("net");return new Metrics(r.getLong("orders"),completed,r.getLong("cancelled"),r.getLong("open_orders"),r.getLong("distinct_buyers"),r.getLong("repeat_buyers"),r.getBigDecimal("gross"),r.getBigDecimal("discounts"),net,r.getBigDecimal("fees"),r.getBigDecimal("cash"),r.getBigDecimal("simulated"),completed==0?ZERO:net.divide(BigDecimal.valueOf(completed),2,RoundingMode.HALF_UP));},args);
        var daily=db.query(COHORT+"SELECT DATE(CONVERT_TZ(created_at,'+00:00','+05:30')) AS report_day,count(*) orders,COUNT(CASE WHEN "+PAID+" THEN 1 END) completed,"+sum("subtotal-discount_amount")+" net,"+
            "COALESCE(SUM(CASE WHEN status='COMPLETED' AND payment_status='COLLECTED' THEN payment_amount ELSE 0 END),0) cash,COALESCE(SUM(CASE WHEN status='COMPLETED' AND payment_status='SUCCESS' THEN payment_amount ELSE 0 END),0) simulated FROM cohort GROUP BY report_day ORDER BY report_day",
            (r,n)->new Day(r.getObject("report_day",LocalDate.class),r.getLong("orders"),r.getLong("completed"),r.getBigDecimal("net"),r.getBigDecimal("cash"),r.getBigDecimal("simulated")),args);
        Map<LocalDate,Day> byDay=new HashMap<>();daily.forEach(d->byDay.put(d.date(),d));
        List<Day> filled=range.from().datesUntil(range.to().plusDays(1)).map(d->byDay.getOrDefault(d,new Day(d,0,0,ZERO,ZERO,ZERO))).toList();
        List<Product> products=db.query(COHORT+"SELECT i.product_id,i.product_name,i.variant_label,sum(i.quantity) units,count(*) orders,sum(i.unit_price*i.quantity) gross FROM cohort o JOIN order_items i ON i.order_id=o.id WHERE o."+PAID+" GROUP BY i.product_id,i.product_name,i.variant_label ORDER BY gross DESC,i.product_id,i.product_name,i.variant_label LIMIT 100",
            (r,n)->new Product(r.getObject(1,UUID.class),r.getString(2),r.getString(3),r.getLong(4),r.getLong(5),r.getBigDecimal(6)),args);
        List<Campaign> campaigns=db.query(COHORT+"SELECT offer_id,offer_title,count(*) orders,sum(discount_amount) discounts,sum(subtotal-discount_amount) net FROM cohort WHERE "+PAID+" AND offer_id IS NOT NULL GROUP BY offer_id,offer_title ORDER BY net DESC,offer_id LIMIT 100",
            (r,n)->new Campaign(r.getObject(1,UUID.class),r.getString(2),r.getLong(3),r.getBigDecimal(4),r.getBigDecimal(5)),args);
        List<Business> businesses=business==null?db.query(COHORT+"SELECT business_id,business_name,count(*) completed,sum(subtotal-discount_amount) net,COALESCE(SUM(CASE WHEN payment_status='COLLECTED' THEN payment_amount ELSE 0 END),0) cash,COALESCE(SUM(CASE WHEN payment_status='SUCCESS' THEN payment_amount ELSE 0 END),0) simulated FROM cohort WHERE "+PAID+" GROUP BY business_id,business_name ORDER BY net DESC,business_id LIMIT 100",
            (r,n)->new Business(r.getObject(1,UUID.class),r.getString(2),r.getLong(3),r.getBigDecimal(4),r.getBigDecimal(5),r.getBigDecimal(6)),args):List.of();
        return new Dashboard(range,metrics,filled,products,campaigns,businesses);
    }
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public String exportOwner(UUID user,UUID id,String kind,LocalDate from,LocalDate to){growth.requireOwner(user,id);validateKind(kind,false);return export(dashboard(id,range(from,to)),kind);}
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public String exportAdmin(String kind,LocalDate from,LocalDate to){validateKind(kind,true);return export(dashboard(null,range(from,to)),kind);}
    private static void validateKind(String kind,boolean admin){if(!Set.of("daily","products","campaigns").contains(kind)&&!(admin&&kind.equals("businesses")))throw bad("Unknown report type");}
    static String csvCell(String value){
        String s=Objects.requireNonNullElse(value,""),trim=s.stripLeading();
        if(!trim.isEmpty()&&"=+-@".indexOf(trim.charAt(0))>=0||s.startsWith("\t")||s.startsWith("\r")||s.startsWith("\n"))s="'"+s;
        return "\""+s.replace("\"","\"\"")+"\"";
    }
    private static void row(StringBuilder out,Object... cells){out.append(String.join(",",Arrays.stream(cells).map(v->v instanceof Number?v.toString():csvCell(String.valueOf(v))).toList())).append("\r\n");}
    private static String export(Dashboard d,String kind){
        var out=new StringBuilder();
        switch(kind){
            case "daily"->{row(out,"date_ist","orders_created","completed_paid","net_merchandise_inr","recorded_cash_inr","simulated_upi_inr");for(Day day:d.daily())row(out,day.date(),day.orders(),day.completedPaid(),day.netMerchandise(),day.recordedCash(),day.simulatedUpi());}
            case "products"->{row(out,"product_id","snapshot_name","variant","units","completed_orders","gross_before_basket_discount_inr");for(Product p:d.products())row(out,p.productId(),p.name(),p.variantLabel(),p.units(),p.orders(),p.grossMerchandise());}
            case "campaigns"->{row(out,"offer_id","snapshot_title","completed_orders","basket_discounts_inr","net_merchandise_inr");for(Campaign c:d.campaigns())row(out,c.offerId(),c.title(),c.orders(),c.discounts(),c.netMerchandise());}
            case "businesses"->{row(out,"business_id","snapshot_name","completed_orders","net_merchandise_inr","recorded_cash_inr","simulated_upi_inr");for(Business b:d.businesses())row(out,b.businessId(),b.name(),b.completedPaid(),b.netMerchandise(),b.recordedCash(),b.simulatedUpi());}
            default->throw bad("Unknown report type");
        }
        return out.toString();
    }
}
