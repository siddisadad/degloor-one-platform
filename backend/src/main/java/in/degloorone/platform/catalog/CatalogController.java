package in.degloorone.platform.catalog;
import in.degloorone.platform.auth.AuthService;
import in.degloorone.platform.business.BusinessService;
import in.degloorone.platform.services.ServiceMarketplace;
import in.degloorone.platform.jobs.EmploymentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/v1")
public class CatalogController {
    private final CatalogService catalog; private final BusinessService businesses;private final ServiceMarketplace services;private final EmploymentService jobs;
    public CatalogController(CatalogService catalog,BusinessService businesses,ServiceMarketplace services,EmploymentService jobs){this.catalog=catalog;this.businesses=businesses;this.services=services;this.jobs=jobs;}
    public record ProductInput(@NotBlank @Size(max=150) String name,@NotBlank @Size(max=80) String category,@Size(max=1000) String description,@NotNull @DecimalMin("0.00") @Digits(integer=10,fraction=2) BigDecimal price,boolean inStock,boolean published,@Size(max=60) String sku,@Size(max=80) String variantLabel,@Min(0) @Max(1000000) Integer stockQuantity,@Size(max=100) String variantGroup){}
    public record SearchResult(List<BusinessService.PublicBusiness> businesses,List<CatalogService.Product> products,List<ServiceMarketplace.PublicProvider> services,List<EmploymentService.PublicJob> jobs){}
    @GetMapping("/businesses/{id}/products") List<CatalogService.Product> publicProducts(@PathVariable UUID id,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){businesses.publicById(id);return catalog.publicProducts(id,null,"","",page,size);}
    @GetMapping("/businesses/{id}/products/mine") List<CatalogService.Product> own(@AuthenticationPrincipal AuthService.User user,@PathVariable UUID id){return catalog.own(user.id(),id);}
    @PostMapping("/businesses/{id}/products") @ResponseStatus(HttpStatus.CREATED) CatalogService.Product create(@AuthenticationPrincipal AuthService.User user,@PathVariable UUID id,@Valid @RequestBody ProductInput r){return catalog.create(user.id(),id,r);}
    @PutMapping("/products/{id}") CatalogService.Product update(@AuthenticationPrincipal AuthService.User user,@PathVariable UUID id,@Valid @RequestBody ProductInput r){return catalog.update(user.id(),id,r);}
    @DeleteMapping("/products/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) void unpublish(@AuthenticationPrincipal AuthService.User user,@PathVariable UUID id){catalog.unpublish(user.id(),id);}
    @GetMapping("/search") SearchResult search(@RequestParam(defaultValue="") String q,@RequestParam(defaultValue="all") String type,@RequestParam(required=false) UUID cityId,@RequestParam(defaultValue="") String category,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20")int size){
        if(!Set.of("all","business","product","service","job").contains(type))throw new org.springframework.web.server.ResponseStatusException(HttpStatus.BAD_REQUEST,"Unsupported search type");
        return new SearchResult(Set.of("all","business").contains(type)?businesses.discover(cityId,category,q,page,size):List.of(),
            Set.of("all","product").contains(type)?catalog.publicProducts(null,cityId,category,q,page,size):List.of(),
            Set.of("all","service").contains(type)?services.discover(q,cityId,null,category.equalsIgnoreCase("Services")?"":category,false,0,page,size):List.of(),
            Set.of("all","job").contains(type)?jobs.discover(q,cityId,category.equalsIgnoreCase("Jobs")?"":category,null,page,size):List.of());
    }
}
