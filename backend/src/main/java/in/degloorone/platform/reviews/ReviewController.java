package in.degloorone.platform.reviews;

import in.degloorone.platform.auth.AuthService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1")
public class ReviewController {
    private final ReviewService reviews;
    public ReviewController(ReviewService reviews){this.reviews=reviews;}
    public record Input(UUID orderId,UUID serviceRequestId,@NotNull @Min(1) @Max(5)Integer rating,@Size(max=1000)String comment){}
    public record Report(@NotBlank @Size(max=500)String reason){}
    public enum Decision { KEEP,HIDE,RESTORE }
    public record Moderation(@NotNull Decision decision,@NotBlank @Size(max=500)String note){}
    @PostMapping("/reviews") @ResponseStatus(HttpStatus.CREATED) ReviewService.OwnReview create(@AuthenticationPrincipal AuthService.User u,@Valid @RequestBody Input body){return reviews.create(u.id(),body);}
    @GetMapping("/reviews/mine") ReviewService.OwnReview mine(@AuthenticationPrincipal AuthService.User u,@RequestParam(required=false)UUID orderId,@RequestParam(required=false)UUID serviceRequestId){return reviews.mine(u.id(),orderId,serviceRequestId);}
    @GetMapping("/businesses/{id}/reviews") ReviewService.PublicReviews business(@PathVariable UUID id,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return reviews.publicReviews(id,false,page,size);}
    @GetMapping("/services/providers/{id}/reviews") ReviewService.PublicReviews provider(@PathVariable UUID id,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return reviews.publicReviews(id,true,page,size);}
    @PostMapping("/reviews/{id}/reports") @ResponseStatus(HttpStatus.CREATED) ReviewService.ReportView report(@AuthenticationPrincipal AuthService.User u,@PathVariable UUID id,@Valid @RequestBody Report body){return reviews.report(u.id(),id,body);}
    @GetMapping("/admin/reviews") List<ReviewService.ModerationRow> all(@RequestParam(defaultValue="")String status,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return reviews.all(status,page,size);}
    @GetMapping("/admin/reviews/reported") List<ReviewService.ModerationRow> queue(@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return reviews.queue(page,size);}
    @GetMapping("/admin/reviews/{id}") ReviewService.ModerationDetail detail(@PathVariable UUID id){return reviews.modDetail(id);}
    @PostMapping("/admin/reviews/{id}/moderate") ReviewService.ModerationDetail moderate(@AuthenticationPrincipal AuthService.User u,@PathVariable UUID id,@Valid @RequestBody Moderation body){return reviews.moderate(u.id(),id,body);}
}
