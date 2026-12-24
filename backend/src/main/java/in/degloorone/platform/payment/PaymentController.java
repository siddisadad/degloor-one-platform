package in.degloorone.platform.payment;
import in.degloorone.platform.auth.AuthService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.*;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1")
public class PaymentController {
    private final PaymentService payments;private final PaymentSandbox sandbox;
    public PaymentController(PaymentService payments,PaymentSandbox sandbox){this.payments=payments;this.sandbox=sandbox;}
    public record Create(@NotNull UUID orderId){}
    public enum Outcome { SUCCESS, FAILED }
    public record Simulation(@NotNull Outcome outcome){}
    @GetMapping("/payments/options") Map<String,Boolean> options(){return Map.of("sandboxEnabled",sandbox.enabled());}
    @PostMapping("/payments/create") PaymentService.Attempt create(@AuthenticationPrincipal AuthService.User user,@Valid @RequestBody Create body){return payments.create(user.id(),body.orderId());}
    @GetMapping("/payments/orders/{orderId}") PaymentService.PaymentView get(@AuthenticationPrincipal AuthService.User user,@PathVariable UUID orderId){return payments.customer(user.id(),orderId);}
    @PostMapping("/payments/sandbox/{attemptId}/simulate") PaymentService.PaymentView simulate(@AuthenticationPrincipal AuthService.User user,@PathVariable UUID attemptId,@Valid @RequestBody Simulation body){return payments.simulate(user.id(),attemptId,body.outcome());}
    @PostMapping(value="/payments/webhook",consumes="application/json") PaymentService.PaymentView webhook(
        @RequestHeader(value="X-Sandbox-Timestamp",required=false) String time,
        @RequestHeader(value="X-Sandbox-Signature",required=false) String signature,HttpServletRequest request)throws IOException{
        sandbox.requireEnabled();
        if(request.getContentLengthLong()>4096)throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,"Sandbox event exceeds size limit");
        byte[] raw=request.getInputStream().readNBytes(4097);
        if(raw.length>4096)throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,"Sandbox event exceeds size limit");
        return payments.webhook(time,signature,raw);
    }
    @GetMapping("/admin/payments") List<PaymentService.PaymentSummary> list(@RequestParam(defaultValue="") String status,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20")int size){return payments.list(status,page,size);}
    @GetMapping("/admin/payments/{orderId}") PaymentService.PaymentView detail(@PathVariable UUID orderId){return payments.view(orderId);}
}
