package in.degloorone.platform.notifications;

import in.degloorone.platform.auth.AuthService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1/notifications")
public class NotificationController {
    private final NotificationService notifications;
    public NotificationController(NotificationService notifications){this.notifications=notifications;}
    public record PreferenceInput(@NotNull Boolean inAppEnabled){}
    @GetMapping NotificationService.Inbox inbox(@AuthenticationPrincipal AuthService.User u,@RequestParam(defaultValue="false")boolean unread,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return notifications.inbox(u.id(),unread,page,size);}
    @PutMapping("/{id}/read") NotificationService.Item read(@AuthenticationPrincipal AuthService.User u,@PathVariable UUID id){return notifications.read(u.id(),id);}
    @PutMapping("/read-all") @ResponseStatus(HttpStatus.NO_CONTENT) void readAll(@AuthenticationPrincipal AuthService.User u){notifications.readAll(u.id());}
    @GetMapping("/preferences") NotificationService.Preference preference(@AuthenticationPrincipal AuthService.User u){return notifications.preference(u.id());}
    @PutMapping("/preferences") NotificationService.Preference preference(@AuthenticationPrincipal AuthService.User u,@Valid @RequestBody PreferenceInput body){return notifications.preference(u.id(),body.inAppEnabled());}
}
