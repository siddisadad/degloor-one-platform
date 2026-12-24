package in.degloorone.platform.delivery;
import in.degloorone.platform.auth.AuthService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1")
public class DeliveryController {
    private final DeliveryService delivery;private final DeliveryZones zones;
    public DeliveryController(DeliveryService delivery,DeliveryZones zones){this.delivery=delivery;this.zones=zones;}
    public record ZoneInput(@NotBlank @Size(max=100)String name,@NotNull @DecimalMin("0") @DecimalMax("1000") @Digits(integer=4,fraction=2) BigDecimal fee, @NotNull Boolean active){}
    public record PartnerInput(@NotNull UUID cityId,@NotBlank @Pattern(regexp="[6-9][0-9]{9}")String phone,@NotBlank @Size(max=100)String vehicle){}
    public enum ReviewDecision { APPROVED, REJECTED }
    public record Review(@NotNull ReviewDecision decision,@Size(max=500)String note){}
    public record Availability(@NotNull Boolean available){}
    public record Assignment(@NotNull UUID partnerId){}
    public record Decision(@NotNull Boolean accept){}
    public enum Progress { PICKED_UP, IN_TRANSIT, DELIVERED }
    public record Update(@NotNull Progress status,boolean cashCollected){}

    @GetMapping("/delivery/options") DeliveryZones.Options options(@AuthenticationPrincipal AuthService.User user,@RequestParam UUID addressId){return zones.options(user.id(),addressId);}
    @GetMapping("/admin/delivery-zones") List<DeliveryZones.Zone> zones(){return zones.list();}
    @PutMapping("/admin/delivery-zones/{cityId}/{postalCode}") DeliveryZones.Zone zone(@AuthenticationPrincipal AuthService.User user,@PathVariable UUID cityId,@PathVariable String postalCode,@Valid @RequestBody ZoneInput input){return zones.save(user.id(),cityId,postalCode,input);}
    @GetMapping("/delivery-partners/me") DeliveryService.Partner profile(@AuthenticationPrincipal AuthService.User user){return delivery.profile(user.id());}
    @PutMapping("/delivery-partners/me") DeliveryService.Partner submit(@AuthenticationPrincipal AuthService.User user,@Valid @RequestBody PartnerInput body){return delivery.submit(user.id(),body);}
    @PutMapping("/delivery-partners/me/availability") DeliveryService.Partner available(@AuthenticationPrincipal AuthService.User user,@Valid @RequestBody Availability body){return delivery.available(user.id(),body.available());}
    @GetMapping("/admin/delivery-partners") List<DeliveryService.Partner> partners(@RequestParam(defaultValue="") String status,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return delivery.partners(status,page,size);}
    @PostMapping("/admin/delivery-partners/{id}/verification") DeliveryService.Partner review(@AuthenticationPrincipal AuthService.User user,@PathVariable UUID id,@Valid @RequestBody Review body){return delivery.review(user.id(),id,body);}
    @GetMapping("/admin/deliveries") List<DeliveryService.Summary> list(@RequestParam(defaultValue="")String status,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return delivery.adminList(status,page,size);}
    @PostMapping("/admin/deliveries/{id}/assign") DeliveryService.Detail assign(@AuthenticationPrincipal AuthService.User user,@PathVariable UUID id,@Valid @RequestBody Assignment body){return delivery.assign(user.id(),id,body.partnerId());}
    @GetMapping("/delivery-partners/me/assignments") List<DeliveryService.Summary> assignments(@AuthenticationPrincipal AuthService.User user,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return delivery.assignments(user.id(),page,size);}
    @GetMapping("/deliveries/{id}") DeliveryService.Detail track(@AuthenticationPrincipal AuthService.User user,@PathVariable UUID id){return delivery.detail(user.id(),id);}
    @PostMapping("/deliveries/{id}/accept") DeliveryService.Detail accept(@AuthenticationPrincipal AuthService.User user,@PathVariable UUID id,@Valid @RequestBody Decision decision){return delivery.decide(user.id(),id,decision.accept());}
    @PostMapping("/deliveries/{id}/status") DeliveryService.Detail status(@AuthenticationPrincipal AuthService.User user,@PathVariable UUID id,@Valid @RequestBody Update input){return delivery.progress(user.id(),id,input);}
}
