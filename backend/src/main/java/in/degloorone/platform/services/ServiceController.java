package in.degloorone.platform.services;

import in.degloorone.platform.auth.AuthService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.OffsetDateTime;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1")
public class ServiceController {
    private final ServiceMarketplace services;
    public ServiceController(ServiceMarketplace services){this.services=services;}
    public record CategoryInput(@NotBlank @Size(max=80) String name,@Size(max=300) String description,@NotNull Boolean active){}
    public record ProfileInput(@NotBlank @Size(max=100)String name,@NotNull UUID cityId,@NotBlank @Size(max=100)String area,
        @NotBlank @Pattern(regexp="[6-9][0-9]{9}")String phone,@NotBlank @Size(max=1000)String description,
        @NotEmpty @Size(max=8)List<@NotNull UUID> categoryIds){}
    public record Availability(@NotNull Boolean available){}
    public enum Decision { APPROVED, REJECTED }
    public record Verification(@NotNull Decision decision,@Size(max=500)String note){}
    public record RequestInput(@NotNull UUID idempotencyKey,@NotNull UUID providerId,@NotNull UUID categoryId,@NotNull UUID addressId,
        @NotBlank @Size(max=1000) String details,@NotNull OffsetDateTime scheduledStart,@NotNull @Min(30) @Max(240) Integer durationMinutes){}
    public enum Status { REQUESTED, ACCEPTED, IN_PROGRESS, AWAITING_CONFIRMATION, COMPLETED, DECLINED, CANCELLED }
    public record Transition(@NotNull Status status){}
    @GetMapping("/services/categories") List<ServiceMarketplace.Category> categories(){return services.categories(false);}
    @GetMapping("/services/providers") List<ServiceMarketplace.PublicProvider> discover(@RequestParam(defaultValue="")String q,@RequestParam(required=false)UUID cityId,
        @RequestParam(required=false)UUID categoryId,@RequestParam(defaultValue="false")boolean availableOnly,@RequestParam(defaultValue="0")double minRating,
        @RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return services.discover(q,cityId,categoryId,"",availableOnly,minRating,page,size);}
    @GetMapping("/services/providers/{id}") ServiceMarketplace.PublicProvider provider(@PathVariable UUID id){return services.publicProvider(id);}
    @GetMapping("/services/me") ServiceMarketplace.Profile profile(@AuthenticationPrincipal AuthService.User u){return services.profile(u.id());}
    @PutMapping("/services/me") ServiceMarketplace.Profile submit(@AuthenticationPrincipal AuthService.User u,@Valid @RequestBody ProfileInput body){return services.submit(u.id(),body);}
    @PutMapping("/services/me/availability") ServiceMarketplace.Profile available(@AuthenticationPrincipal AuthService.User u,@Valid @RequestBody Availability body){return services.available(u.id(),body.available());}
    @GetMapping("/admin/service-categories") List<ServiceMarketplace.Category> allCategories(){return services.categories(true);}
    @PostMapping("/admin/service-categories") @ResponseStatus(HttpStatus.CREATED) ServiceMarketplace.Category createCategory(@AuthenticationPrincipal AuthService.User u,@Valid @RequestBody CategoryInput body){return services.saveCategory(u.id(),null,body);}
    @PutMapping("/admin/service-categories/{id}") ServiceMarketplace.Category updateCategory(@AuthenticationPrincipal AuthService.User u,@PathVariable UUID id,@Valid @RequestBody CategoryInput body){return services.saveCategory(u.id(),id,body);}
    @GetMapping("/admin/service-providers") List<ServiceMarketplace.Profile> profiles(@RequestParam(defaultValue="")String status,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return services.profiles(status,page,size);}
    @PostMapping("/admin/service-providers/{id}/verification") ServiceMarketplace.Profile verify(@AuthenticationPrincipal AuthService.User u,@PathVariable UUID id,@Valid @RequestBody Verification body){return services.verify(u.id(),id,body);}
    @PostMapping("/service-requests") @ResponseStatus(HttpStatus.CREATED) ServiceMarketplace.RequestDetail request(@AuthenticationPrincipal AuthService.User u,@Valid @RequestBody RequestInput body){return services.request(u.id(),body);}
    @GetMapping("/service-requests") List<ServiceMarketplace.RequestSummary> myRequests(@AuthenticationPrincipal AuthService.User u,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return services.customerRequests(u.id(),page,size);}
    @GetMapping("/services/me/requests") List<ServiceMarketplace.RequestSummary> providerRequests(@AuthenticationPrincipal AuthService.User u,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return services.providerRequests(u.id(),page,size);}
    @GetMapping("/service-requests/{id}") ServiceMarketplace.RequestDetail detail(@AuthenticationPrincipal AuthService.User u,@PathVariable UUID id){return services.detail(u.id(),id);}
    @PostMapping("/service-requests/{id}/status") ServiceMarketplace.RequestDetail transition(@AuthenticationPrincipal AuthService.User u,@PathVariable UUID id,@Valid @RequestBody Transition body){return services.transition(u.id(),id,body.status());}
    @GetMapping("/admin/service-requests") List<ServiceMarketplace.RequestSummary> requests(@RequestParam(defaultValue="")String status,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return services.adminRequests(status,page,size);}
}
