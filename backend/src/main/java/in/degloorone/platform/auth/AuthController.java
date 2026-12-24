package in.degloorone.platform.auth;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/v1")
public class AuthController {
    private final AuthService auth;
    public AuthController(AuthService auth){this.auth=auth;}
    public record Register(@NotBlank @Email @Size(max=254) String email,@NotBlank @Size(max=100) String displayName,@NotBlank @Size(min=12,max=72) String password){}
    public record Login(@NotBlank @Email @Size(max=254) String email,@NotBlank @Size(max=72) String password){}
    public record Refresh(@NotBlank @Size(min=43,max=43) String refreshToken){}
    @PostMapping("/auth/register") @ResponseStatus(HttpStatus.CREATED) AuthService.User register(@Valid @RequestBody Register r){return auth.register(r.email(),r.displayName(),r.password());}
    @PostMapping("/auth/login") AuthService.TokenPair login(@Valid @RequestBody Login r){return auth.login(r.email(),r.password());}
    @PostMapping("/auth/refresh") AuthService.TokenPair refresh(@Valid @RequestBody Refresh r){return auth.refresh(r.refreshToken());}
    @PostMapping("/auth/logout") @ResponseStatus(HttpStatus.NO_CONTENT) void logout(@RequestHeader("Authorization") String authorization){auth.logout(authorization.substring(7));}
    @GetMapping("/users/me") AuthService.User me(@AuthenticationPrincipal AuthService.User user){return user;}
}
