package in.degloorone.platform.marketplace;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static in.degloorone.platform.marketplace.MarketplaceController.Status.*;
import static in.degloorone.platform.marketplace.MarketplaceController.Fulfillment.*;

class MarketplaceServiceTest {
    @Test void deliveryCannotSkipOrCompleteWithoutDispatch() {
        assertTrue(MarketplaceService.allowed(PLACED,ACCEPTED,DELIVERY));
        assertFalse(MarketplaceService.allowed(PLACED,COMPLETED,DELIVERY));
        assertTrue(MarketplaceService.allowed(ACCEPTED,PREPARING,DELIVERY));
        assertTrue(MarketplaceService.allowed(PREPARING,READY,DELIVERY));
        assertTrue(MarketplaceService.allowed(READY,OUT_FOR_DELIVERY,DELIVERY));
        assertFalse(MarketplaceService.allowed(READY,COMPLETED,DELIVERY));
        assertTrue(MarketplaceService.allowed(OUT_FOR_DELIVERY,COMPLETED,DELIVERY));
    }
    @Test void pickupAndCancellationAreRestricted() {
        assertTrue(MarketplaceService.allowed(READY,COMPLETED,PICKUP));
        assertFalse(MarketplaceService.allowed(READY,OUT_FOR_DELIVERY,PICKUP));
        assertTrue(MarketplaceService.allowed(READY,CANCELLED,PICKUP));
        assertFalse(MarketplaceService.allowed(OUT_FOR_DELIVERY,CANCELLED,DELIVERY));
        assertFalse(MarketplaceService.allowed(COMPLETED,CANCELLED,DELIVERY));
        assertFalse(MarketplaceService.allowed(CANCELLED,ACCEPTED,PICKUP));
    }
}
