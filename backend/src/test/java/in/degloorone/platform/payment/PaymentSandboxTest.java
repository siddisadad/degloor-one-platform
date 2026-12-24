package in.degloorone.platform.payment;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
class PaymentSandboxTest {
    @Test void signatureCoversTimestampAndRawBytes(){
        var sandbox=new PaymentSandbox(true,"only-local-test-secret-1234567890000");
        String now=Long.toString(Instant.now().getEpochSecond());
        byte[] body="test".getBytes(StandardCharsets.UTF_8);
        String sig=sandbox.sign(now,body);
        assertDoesNotThrow(()->sandbox.verify(now,sig,body));
        assertThrows(ResponseStatusException.class,()->sandbox.verify(now,sig,"changed".getBytes(StandardCharsets.UTF_8)));
        String old=Long.toString(Instant.now().minusSeconds(600).getEpochSecond());
        assertThrows(ResponseStatusException.class,()->sandbox.verify(old,sandbox.sign(old,body),body));
    }
    @Test void sandboxMustBeOptInWithStrongSecret(){
        assertThrows(IllegalStateException.class,()->new PaymentSandbox(true,"weak"));
        var disabled=new PaymentSandbox(false,"");
        assertFalse(disabled.enabled());
        assertThrows(ResponseStatusException.class,disabled::requireEnabled);
    }
}
