package in.degloorone.platform.admin;

import in.degloorone.platform.auth.AuthService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1")
public class OperationsController {
    private final OperationsService ops;
    public OperationsController(OperationsService ops){this.ops=ops;}
    public enum Access { ACTIVE,SUSPENDED }
    public enum AdminRole { GRANT,REVOKE }
    public enum BusinessAccess { APPROVED,SUSPENDED }
    public enum Priority { LOW,NORMAL,HIGH,URGENT }
    public record AccessInput(@NotNull Access access,@NotBlank @Size(max=250)String reason){}
    public record RoleInput(@NotNull AdminRole action,@NotBlank @Size(max=250)String reason){}
    public record Reason(@NotBlank @Size(max=250)String reason){}
    public record BusinessInput(@NotNull BusinessAccess status,@NotBlank @Size(max=250)String reason){}
    public record CaseInput(@NotNull Priority priority,UUID assignedAdminId,@NotBlank @Size(max=250)String reason){}
    public record SettingsInput(@NotNull @PositiveOrZero Long revision,@NotNull @Size(max=300)String publicNotice,@NotNull @Min(1) @Max(720)Integer supportSlaHours){}
    @GetMapping("/platform/notice") Map<String,String> notice(){return Map.of("publicNotice",ops.settings().publicNotice());}
    @GetMapping("/admin/platform/summary") OperationsService.Summary summary(){return ops.summary();}
    @GetMapping("/admin/platform/settings") OperationsService.Settings settings(){return ops.settings();}
    @PutMapping("/admin/platform/settings") OperationsService.Settings settings(@AuthenticationPrincipal AuthService.User user,@Valid @RequestBody SettingsInput input){return ops.settings(user.id(),input);}
    @GetMapping("/admin/platform/users") List<OperationsService.Account> users(@RequestParam(defaultValue="")String q,@RequestParam(defaultValue="")String role,@RequestParam(required=false)Boolean active,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return ops.accounts(q,role,active,page,size);}
    @PutMapping("/admin/platform/users/{id}/access") OperationsService.Account access(@AuthenticationPrincipal AuthService.User user,@PathVariable UUID id,@Valid @RequestBody AccessInput body){return ops.access(user.id(),id,body);}
    @PutMapping("/admin/platform/users/{id}/admin-role") OperationsService.Account role(@AuthenticationPrincipal AuthService.User user,@PathVariable UUID id,@Valid @RequestBody RoleInput body){return ops.role(user.id(),id,body);}
    @PostMapping("/admin/platform/users/{id}/revoke-sessions") OperationsService.Account revoke(@AuthenticationPrincipal AuthService.User user,@PathVariable UUID id,@Valid @RequestBody Reason body){return ops.revoke(user.id(),id,body.reason());}
    @GetMapping("/admin/platform/businesses") List<OperationsService.Business> businesses(@RequestParam(defaultValue="")String q,@RequestParam(defaultValue="")String status,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return ops.businesses(q,status,page,size);}
    @PutMapping("/admin/platform/businesses/{id}/access") OperationsService.Business business(@AuthenticationPrincipal AuthService.User user,@PathVariable UUID id,@Valid @RequestBody BusinessInput body){return ops.businessAccess(user.id(),id,body);}
    @GetMapping("/admin/platform/cases") List<OperationsService.Case> cases(@RequestParam(defaultValue="")String status,@RequestParam(required=false)Priority priority,@RequestParam(required=false)UUID assignedAdminId,@RequestParam(defaultValue="false")boolean overdue,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return ops.cases(status,priority,assignedAdminId,overdue,page,size);}
    @PutMapping("/admin/platform/cases/{id}") OperationsService.Case assign(@AuthenticationPrincipal AuthService.User user,@PathVariable UUID id,@Valid @RequestBody CaseInput body){return ops.assign(user.id(),id,body);}
    @GetMapping("/admin/platform/audit") List<OperationsService.Audit> audit(@RequestParam(defaultValue="")String action,@RequestParam(required=false)UUID actorId,@RequestParam(required=false)UUID entityId,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return ops.audit(action,actorId,entityId,page,size);}
    @PostMapping("/admin/platform/sessions/cleanup") Map<String,Integer> clean(@AuthenticationPrincipal AuthService.User user){return Map.of("removed",ops.cleanup(user.id()));}
}
