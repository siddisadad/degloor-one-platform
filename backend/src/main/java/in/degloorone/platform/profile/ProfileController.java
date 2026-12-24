package in.degloorone.platform.profile;

import in.degloorone.platform.auth.AuthService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/users/me")
public class ProfileController {
    private final ProfileService service;
    public ProfileController(ProfileService service) { this.service = service; }

    public record ProfileInput(@NotBlank @Size(max = 100) String displayName) {}
    public record AddressInput(
        @NotBlank @Size(max = 50) String label,
        @NotBlank @Size(max = 100) String recipientName,
        @NotBlank @Pattern(regexp = "[6-9][0-9]{9}") String phone,
        @NotBlank @Size(max = 250) String line1,
        @Size(max = 250) String line2,
        @NotBlank @Size(max = 100) String area,
        @NotNull UUID cityId,
        @NotBlank @Pattern(regexp = "[1-9][0-9]{5}") String postalCode,
        boolean isDefault
    ) {}

    @PutMapping AuthService.User update(@AuthenticationPrincipal AuthService.User user, @Valid @RequestBody ProfileInput input) {
        return service.updateName(user.id(), input);
    }
    @GetMapping("/addresses") List<ProfileService.Address> addresses(@AuthenticationPrincipal AuthService.User user) {
        return service.addresses(user.id());
    }
    @PostMapping("/addresses") @ResponseStatus(HttpStatus.CREATED)
    ProfileService.Address create(@AuthenticationPrincipal AuthService.User user, @Valid @RequestBody AddressInput input) {
        return service.create(user.id(), input);
    }
    @PutMapping("/addresses/{id}") ProfileService.Address updateAddress(@AuthenticationPrincipal AuthService.User user, @PathVariable UUID id, @Valid @RequestBody AddressInput input) {
        return service.update(user.id(), id, input);
    }
    @PutMapping("/addresses/{id}/default") ProfileService.Address setDefault(@AuthenticationPrincipal AuthService.User user, @PathVariable UUID id) {
        return service.setDefault(user.id(), id);
    }
    @DeleteMapping("/addresses/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal AuthService.User user, @PathVariable UUID id) { service.delete(user.id(), id); }
}
