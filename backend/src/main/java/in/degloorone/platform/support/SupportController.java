package in.degloorone.platform.support;

import in.degloorone.platform.auth.AuthService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1")
public class SupportController {
    private final SupportService support;
    public SupportController(SupportService support){this.support=support;}
    public record Input(@NotNull UUID idempotencyKey,UUID orderId,UUID serviceRequestId,@NotBlank @Size(max=120)String subject,@NotBlank @Size(max=2000)String description){}
    public enum Status { OPEN, IN_REVIEW, RESOLVED }
    public record Update(@NotNull Status status,@NotBlank @Size(max=1000)String response){}
    @PostMapping("/complaints") @ResponseStatus(HttpStatus.CREATED) SupportService.Detail create(@AuthenticationPrincipal AuthService.User u,@Valid @RequestBody Input body){return support.create(u.id(),body);}
    @GetMapping("/complaints") List<SupportService.Summary> list(@AuthenticationPrincipal AuthService.User u,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return support.mine(u.id(),page,size);}
    @GetMapping("/complaints/{id}") SupportService.Detail detail(@AuthenticationPrincipal AuthService.User u,@PathVariable UUID id){return support.detail(u.id(),id);}
    @GetMapping("/admin/complaints") List<SupportService.Summary> queue(@RequestParam(defaultValue="")String status,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return support.queue(status,page,size);}
    @GetMapping("/admin/complaints/{id}") SupportService.Detail adminDetail(@PathVariable UUID id){return support.view(id);}
    @PostMapping("/admin/complaints/{id}/status") SupportService.Detail update(@AuthenticationPrincipal AuthService.User u,@PathVariable UUID id,@Valid @RequestBody Update body){return support.update(u.id(),id,body);}
    @GetMapping("/admin/community/summary") SupportService.Monitor monitor(){return support.monitor();}
}
