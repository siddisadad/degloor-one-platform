package in.degloorone.platform.payment;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Local test gateway only. No connection to a bank or actual UPI provider. */
@Component
public class PaymentSandbox {
    private final boolean enabled;
    private final byte[] secret;
    public PaymentSandbox(@Value("${app.payment-sandbox-enabled:false}") boolean enabled,
                          @Value("${app.payment-sandbox-secret:}") String secret) {
        this.enabled=enabled;this.secret=secret.getBytes(StandardCharsets.UTF_8);
        if(enabled&&this.secret.length<32)throw new IllegalStateException("Payment sandbox requires a secret of at least 32 bytes");
    }
    public boolean enabled(){return enabled;}
    public void requireEnabled(){if(!enabled)throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Local payment sandbox is disabled");}
    public String sign(String timestamp,byte[] body){
        requireEnabled();
        try{Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(secret,"HmacSHA256"));
            mac.update((timestamp+".").getBytes(StandardCharsets.UTF_8));return HexFormat.of().formatHex(mac.doFinal(body));}
        catch(Exception e){throw new IllegalStateException("Unable to sign sandbox message",e);}
    }
    public void verify(String timestamp,String signature,byte[] body){
        requireEnabled();
        try{
            long time=Long.parseLong(timestamp),now=Instant.now().getEpochSecond();
            if(time<now-300||time>now+300||body.length>4096||!signature.matches("[a-f0-9]{64}"))throw new IllegalArgumentException();
            if(!MessageDigest.isEqual(HexFormat.of().parseHex(sign(timestamp,body)),HexFormat.of().parseHex(signature)))throw new IllegalArgumentException();
        }catch(IllegalArgumentException|NullPointerException e){throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Invalid or expired sandbox signature");}
    }
}
