package in.degloorone.platform.auth;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
@Tag(name="Authentication",description="Register, sign in, refresh and revoke opaque bearer tokens")
@RestController @RequestMapping("/api/v1")
public class AuthController {
    private final AuthService auth;
    public AuthController(AuthService auth){this.auth=auth;}
    public record Register(@NotBlank @Email @Size(max=254) String email,@NotBlank @Size(max=100) String displayName,@NotBlank @Size(min=12,max=72) @Schema(accessMode=Schema.AccessMode.WRITE_ONLY,format="password") String password){}
    public record Login(@NotBlank @Email @Size(max=254) String email,@NotBlank @Size(max=72) @Schema(accessMode=Schema.AccessMode.WRITE_ONLY,format="password") String password){}
    public record Refresh(@NotBlank @Size(min=43,max=43) String refreshToken){}
    @Operation(summary="Register a customer",description="Creates a customer account; sign in separately to obtain tokens.")
    @PostMapping("/auth/register") @ResponseStatus(HttpStatus.CREATED) AuthService.User register(@Valid @RequestBody Register r){return auth.register(r.email(),r.displayName(),r.password());}
    @Operation(summary="Sign in and obtain access token",description="Copy accessToken from the response and select Authorize in Swagger UI. The token is opaque and expires after 900 seconds.")
    @PostMapping("/auth/login") AuthService.TokenPair login(@Valid @RequestBody Login r){return auth.login(r.email(),r.password());}
    @Operation(summary="Rotate an existing refresh token",description="Returns a new access token and refresh token. Use the new access token in Authorize.")
    @PostMapping("/auth/refresh") AuthService.TokenPair refresh(@Valid @RequestBody Refresh r){return auth.refresh(r.refreshToken());}
    @Operation(summary="Revoke the current session",description="Use the bearer token configured through Authorize.")
    @PostMapping("/auth/logout") @ResponseStatus(HttpStatus.NO_CONTENT) void logout(@Parameter(hidden=true) @RequestHeader("Authorization") String authorization){auth.logout(authorization.substring(7));}
    @Operation(summary="Get the signed-in account")
    @GetMapping("/users/me") AuthService.User me(@AuthenticationPrincipal AuthService.User user){return user;}
}
