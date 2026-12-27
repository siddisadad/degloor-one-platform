package in.degloorone.platform.growth;

import in.degloorone.platform.auth.AuthService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@RestController @RequestMapping("/api/v1")
public class GrowthController {
    private final GrowthService growth;
    private final SalesAnalytics analytics;
    public GrowthController(GrowthService growth,SalesAnalytics analytics){this.growth=growth;this.analytics=analytics;}
    public enum DiscountType { PERCENT,FIXED }
    public enum OfferState { ACTIVE,PAUSED,REMOVED }
    public record OfferInput(@NotBlank @Size(max=120) String title,@Size(max=500) String description,
        @NotNull DiscountType discountType,@NotNull @DecimalMin("0.01") @Digits(integer=10,fraction=2) BigDecimal discountValue,
        @NotNull @DecimalMin("0") @Digits(integer=14,fraction=2) BigDecimal minimumSubtotal,
        @NotNull OffsetDateTime startsAt,@NotNull OffsetDateTime endsAt){}
    public record OfferChange(@NotNull OfferState status){}
    public record Removal(@NotBlank @Size(max=500) String note){}
    public record FeatureInput(@NotNull UUID businessId,UUID productId,@NotNull OffsetDateTime startsAt,@NotNull OffsetDateTime endsAt){}
    public record FeatureChange(@NotNull Boolean active){}
    public record PlanInput(@NotBlank @Size(max=80) String name,@NotBlank @Size(max=500) String description,
        @DecimalMin("0") @Digits(integer=10,fraction=2) BigDecimal monthlyPrice,@NotNull Boolean active){}
    public record Assignment(@NotBlank @Pattern(regexp="[A-Z][A-Z0-9_]{0,29}") String planCode,@NotNull LocalDate startsOn,@NotNull LocalDate endsOn){}
    @GetMapping("/offers") List<GrowthService.Offer> publicOffers(@RequestParam(required=false) UUID cityId,@RequestParam(required=false) UUID businessId,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return growth.publicOffers(cityId,businessId,page,size);}
    @GetMapping("/businesses/{id}/offers/mine") List<GrowthService.Offer> ownOffers(@AuthenticationPrincipal AuthService.User u,@PathVariable UUID id,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return growth.ownOffers(u.id(),id,page,size);}
    @PostMapping("/businesses/{id}/offers") @ResponseStatus(HttpStatus.CREATED) GrowthService.Offer create(@AuthenticationPrincipal AuthService.User u,@PathVariable UUID id,@Valid @RequestBody OfferInput b){return growth.createOffer(u.id(),id,b);}
    @PutMapping("/businesses/{business}/offers/{id}/status") GrowthService.Offer change(@AuthenticationPrincipal AuthService.User u,@PathVariable UUID business,@PathVariable UUID id,@Valid @RequestBody OfferChange b){return growth.changeOffer(u.id(),business,id,b.status());}
    @GetMapping("/admin/offers") List<GrowthService.Offer> offers(@RequestParam(required=false) OfferState status,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return growth.adminOffers(status,page,size);}
    @PostMapping("/admin/offers/{id}/remove") GrowthService.Offer remove(@AuthenticationPrincipal AuthService.User u,@PathVariable UUID id,@Valid @RequestBody Removal b){return growth.removeOffer(u.id(),id,b.note());}
    @GetMapping("/featured") List<GrowthService.Feature> featured(@RequestParam(required=false) UUID cityId,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return growth.publicFeatures(cityId,page,size);}
    @GetMapping("/admin/featured") List<GrowthService.Feature> features(@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return growth.features(page,size);}
    @PostMapping("/admin/featured") GrowthService.Feature feature(@AuthenticationPrincipal AuthService.User u,@Valid @RequestBody FeatureInput b){return growth.saveFeature(u.id(),b);}
    @PutMapping("/admin/featured/{id}/status") GrowthService.Feature featureStatus(@AuthenticationPrincipal AuthService.User u,@PathVariable UUID id,@Valid @RequestBody FeatureChange b){return growth.featureStatus(u.id(),id,b.active());}
    @GetMapping("/subscription-plans") List<GrowthService.Plan> plans(){return growth.plans(false);}
    @GetMapping("/admin/subscription-plans") List<GrowthService.Plan> allPlans(){return growth.plans(true);}
    @PutMapping("/admin/subscription-plans/{code}") GrowthService.Plan plan(@AuthenticationPrincipal AuthService.User u,@PathVariable String code,@Valid @RequestBody PlanInput b){return growth.savePlan(u.id(),code,b);}
    @GetMapping("/businesses/{id}/subscription") GrowthService.Subscription subscription(@AuthenticationPrincipal AuthService.User u,@PathVariable UUID id){return growth.subscription(u.id(),id);}
    @GetMapping("/admin/businesses/{id}/subscription") GrowthService.Subscription adminSubscription(@PathVariable UUID id){return growth.adminSubscription(id);}
    @PutMapping("/admin/businesses/{id}/subscription") GrowthService.Subscription assign(@AuthenticationPrincipal AuthService.User u,@PathVariable UUID id,@Valid @RequestBody Assignment b){return growth.assign(u.id(),id,b);}
    @GetMapping("/admin/growth/businesses") List<GrowthService.BusinessRef> businesses(@RequestParam(defaultValue="")String q,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return growth.businesses(q,page,size);}
    @GetMapping("/businesses/{id}/analytics") SalesAnalytics.Dashboard dashboard(@AuthenticationPrincipal AuthService.User u,@PathVariable UUID id,@RequestParam(required=false) LocalDate from,@RequestParam(required=false)LocalDate to){return analytics.owner(u.id(),id,from,to);}
    @GetMapping("/admin/growth/analytics") SalesAnalytics.Dashboard adminDashboard(@RequestParam(required=false)LocalDate from,@RequestParam(required=false)LocalDate to){return analytics.admin(from,to);}
    @GetMapping("/businesses/{id}/reports/{kind}.csv") ResponseEntity<String> export(@AuthenticationPrincipal AuthService.User u,@PathVariable UUID id,@PathVariable String kind,@RequestParam(required=false)LocalDate from,@RequestParam(required=false)LocalDate to){return csv(kind,analytics.exportOwner(u.id(),id,kind,from,to));}
    @GetMapping("/admin/growth/reports/{kind}.csv") ResponseEntity<String> adminExport(@PathVariable String kind,@RequestParam(required=false)LocalDate from,@RequestParam(required=false)LocalDate to){return csv(kind,analytics.exportAdmin(kind,from,to));}
    private static ResponseEntity<String> csv(String kind,String body){return ResponseEntity.ok().contentType(MediaType.parseMediaType("text/csv;charset=UTF-8")).header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=\"degloor-"+kind+".csv\"").header(HttpHeaders.CACHE_CONTROL,"no-store").body(body);}
}
