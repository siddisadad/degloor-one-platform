package in.degloorone.platform.services;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static in.degloorone.platform.services.ServiceController.Status.*;

class ServiceMarketplaceTest {
    @Test void providerCannotConfirmCompletionAndCustomerCannotAccept(){
        assertTrue(ServiceMarketplace.allowed(REQUESTED,ACCEPTED,false));
        assertFalse(ServiceMarketplace.allowed(REQUESTED,ACCEPTED,true));
        assertTrue(ServiceMarketplace.allowed(ACCEPTED,IN_PROGRESS,false));
        assertTrue(ServiceMarketplace.allowed(IN_PROGRESS,AWAITING_CONFIRMATION,false));
        assertFalse(ServiceMarketplace.allowed(AWAITING_CONFIRMATION,COMPLETED,false));
        assertTrue(ServiceMarketplace.allowed(AWAITING_CONFIRMATION,COMPLETED,true));
    }
    @Test void cancellationAndTerminalStatesAreRestricted(){
        assertTrue(ServiceMarketplace.allowed(REQUESTED,CANCELLED,true));
        assertTrue(ServiceMarketplace.allowed(ACCEPTED,CANCELLED,true));
        assertFalse(ServiceMarketplace.allowed(IN_PROGRESS,CANCELLED,true));
        assertTrue(ServiceMarketplace.allowed(REQUESTED,DECLINED,false));
        assertFalse(ServiceMarketplace.allowed(COMPLETED,CANCELLED,true));
        assertFalse(ServiceMarketplace.allowed(CANCELLED,ACCEPTED,false));
    }
}
