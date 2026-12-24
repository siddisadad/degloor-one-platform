package in.degloorone.platform.marketplace;

import in.degloorone.platform.auth.AuthService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class MarketplaceController {
    private final MarketplaceService market;
    public MarketplaceController(MarketplaceService market) { this.market = market; }

    public record AddItem(@NotNull UUID productId, @NotNull @Min(1) @Max(99) Integer quantity) {}
    public record ChangeQuantity(@NotNull @Min(1) @Max(99) Integer quantity) {}
    public enum Fulfillment { DELIVERY, PICKUP }
    public enum DeliveryMode { PICKUP, BUSINESS_DELIVERY, PLATFORM_DELIVERY }
    public enum PaymentMethod { CASH, UPI_SANDBOX }
    public enum Status { PLACED, ACCEPTED, PREPARING, READY, OUT_FOR_DELIVERY, COMPLETED, CANCELLED }
    public record Checkout(@NotNull UUID idempotencyKey, @NotNull Fulfillment fulfillment,
                           UUID addressId, @NotBlank @Pattern(regexp="[a-f0-9]{64}") String quote, DeliveryMode deliveryMode, PaymentMethod paymentMethod,
                           @DecimalMin("0") @DecimalMax("1000") @Digits(integer=4,fraction=2) BigDecimal expectedDeliveryFee) {}
    public record Transition(@NotNull Status status, boolean cashCollected) {}

    @GetMapping("/cart")
    MarketplaceService.Cart cart(@AuthenticationPrincipal AuthService.User user) { return market.cart(user.id()); }
    @PostMapping("/cart/items") @ResponseStatus(HttpStatus.CREATED)
    MarketplaceService.Cart add(@AuthenticationPrincipal AuthService.User user, @Valid @RequestBody AddItem body) {
        return market.add(user.id(),body);
    }
    @PutMapping("/cart/items/{id}")
    MarketplaceService.Cart change(@AuthenticationPrincipal AuthService.User user, @PathVariable UUID id, @Valid @RequestBody ChangeQuantity body) {
        return market.change(user.id(),id,body.quantity());
    }
    @DeleteMapping("/cart/items/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@AuthenticationPrincipal AuthService.User user, @PathVariable UUID id) { market.remove(user.id(),id); }
    @PostMapping("/orders") @ResponseStatus(HttpStatus.CREATED)
    MarketplaceService.Order checkout(@AuthenticationPrincipal AuthService.User user, @Valid @RequestBody Checkout body) {
        return market.checkout(user.id(),body);
    }
    @GetMapping("/orders")
    List<MarketplaceService.OrderSummary> orders(@AuthenticationPrincipal AuthService.User user,
        @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return market.customerOrders(user.id(),page,size);
    }
    @GetMapping("/orders/{id}")
    MarketplaceService.Order order(@AuthenticationPrincipal AuthService.User user,@PathVariable UUID id) { return market.customerOrder(user.id(),id); }
    @PostMapping("/orders/{id}/cancel")
    MarketplaceService.Order cancel(@AuthenticationPrincipal AuthService.User user,@PathVariable UUID id) { return market.cancel(user.id(),id); }
    @GetMapping("/businesses/{id}/orders")
    List<MarketplaceService.OrderSummary> businessOrders(@AuthenticationPrincipal AuthService.User user,@PathVariable UUID id,
        @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return market.businessOrders(user.id(),id,page,size);
    }
    @GetMapping("/businesses/{business}/orders/{id}")
    MarketplaceService.Order businessOrder(@AuthenticationPrincipal AuthService.User user,@PathVariable UUID business,@PathVariable UUID id) {
        return market.businessOrder(user.id(),business,id);
    }
    @PostMapping("/businesses/{business}/orders/{id}/status")
    MarketplaceService.Order status(@AuthenticationPrincipal AuthService.User user,@PathVariable UUID business,
        @PathVariable UUID id,@Valid @RequestBody Transition body) {
        return market.transition(user.id(),business,id,body);
    }
}
