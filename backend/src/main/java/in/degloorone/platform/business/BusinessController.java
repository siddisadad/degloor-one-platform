package in.degloorone.platform.business;
import in.degloorone.platform.auth.AuthService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/v1")
public class BusinessController {
    private final BusinessService service;
    public BusinessController(BusinessService service){this.service=service;}
    public record Submit(@NotBlank @Size(max=150) String name,@NotBlank @Size(max=80) String category,@NotNull UUID cityId,@NotBlank @Size(max=100) String area,@NotBlank @Size(max=250) String address,@Size(max=1000) String description){}
    public record PublicProfile(@Pattern(regexp="^$|[6-9][0-9]{9}") String publicPhone,@Size(max=200) String openingHours,@Size(max=1000) String description){}
    public record Review(@NotNull BusinessService.Decision decision,@Size(max=500) String note){}
    @GetMapping("/cities") List<BusinessService.City> cities(){return service.cities();}
    @GetMapping("/businesses") List<BusinessService.PublicBusiness> list(@RequestParam(required=false) UUID cityId,@RequestParam(defaultValue="") String category,@RequestParam(defaultValue="") String q,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){return service.discover(cityId,category,q,page,size);}
    @GetMapping("/businesses/community") List<BusinessService.CommunityListing> community(@RequestParam UUID cityId,@RequestParam(defaultValue="") String category,@RequestParam(defaultValue="") String q,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){return service.community(cityId,category,q,page,size);}
    @GetMapping("/businesses/{id}") BusinessService.PublicBusiness details(@PathVariable UUID id){return service.publicById(id);}
    @GetMapping("/businesses/mine") List<BusinessService.OwnBusiness> mine(@AuthenticationPrincipal AuthService.User user){return service.mine(user.id());}
    @PostMapping("/businesses") @ResponseStatus(HttpStatus.CREATED) BusinessService.OwnBusiness submit(@AuthenticationPrincipal AuthService.User user,@Valid @RequestBody Submit request){return service.submit(user.id(),request);}
    @PutMapping("/businesses/{id}") BusinessService.OwnBusiness update(@AuthenticationPrincipal AuthService.User user,@PathVariable UUID id,@Valid @RequestBody Submit request){return service.resubmit(user.id(),id,request);}
    @PutMapping("/businesses/{id}/profile") BusinessService.OwnBusiness updatePublicProfile(@AuthenticationPrincipal AuthService.User user,@PathVariable UUID id,@Valid @RequestBody PublicProfile request){return service.updatePublicProfile(user.id(),id,request);}
    @GetMapping("/admin/businesses/pending") List<BusinessService.OwnBusiness> pending(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){return service.pending(page,size);}
    @PostMapping("/admin/businesses/{id}/verification") BusinessService.OwnBusiness review(@AuthenticationPrincipal AuthService.User user,@PathVariable UUID id,@Valid @RequestBody Review request){return service.review(user.id(),id,request);}
}
