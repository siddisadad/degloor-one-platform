package in.degloorone.platform.config;

import java.util.*;
import java.util.concurrent.atomic.LongAdder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Bounded, process-local fixed windows. Does not trust client-supplied forwarding headers. */
@Component
public class RequestRateLimiter {
    private record Bucket(long minute,int count){}
    private final Map<String,Bucket> buckets=new HashMap<>();
    private final int apiLimit,authLimit,capacity;
    private final LongAdder rejected=new LongAdder();
    private long lastMinute=Long.MIN_VALUE;
    public RequestRateLimiter(@Value("${app.rate-limit-api-per-minute}")int apiLimit,@Value("${app.rate-limit-auth-per-minute}")int authLimit,@Value("${app.rate-limit-capacity}")int capacity){
        if(apiLimit<1||authLimit<1||capacity<2||capacity>200000)throw new IllegalArgumentException("Invalid rate-limit configuration");
        this.apiLimit=apiLimit;this.authLimit=authLimit;this.capacity=capacity;
    }
    public boolean allow(String address,String bucket){return allow(address,bucket,System.currentTimeMillis());}
    synchronized boolean allow(String address,String bucket,long nowMillis){
        long minute=Math.floorDiv(nowMillis,60000);
        if(minute!=lastMinute){buckets.values().removeIf(v->v.minute()!=minute);lastMinute=minute;}
        String key=address+"|"+bucket;
        Bucket old=buckets.get(key);
        int limit=bucket.equals("api")?apiLimit:authLimit;
        if(old==null&&buckets.size()>=capacity||old!=null&&old.count()>=limit){rejected.increment();return false;}
        buckets.put(key,new Bucket(minute,old==null?1:old.count()+1));return true;
    }
    public long rejected(){return rejected.sum();}
}
