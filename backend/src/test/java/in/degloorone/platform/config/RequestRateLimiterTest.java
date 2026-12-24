package in.degloorone.platform.config;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RequestRateLimiterTest {
    @Test void separatesEndpointsAndAddressesAndResets(){
        var limiter=new RequestRateLimiter(3,2,20);
        assertTrue(limiter.allow("a","login",0));
        assertTrue(limiter.allow("a","login",1));
        assertFalse(limiter.allow("a","login",2));
        assertTrue(limiter.allow("a","api",3));
        assertTrue(limiter.allow("b","login",3));
        assertTrue(limiter.allow("a","login",60000));
        assertEquals(1,limiter.rejected());
    }
    @Test void capacityCannotBeBypassedByInventingAddresses(){
        var limiter=new RequestRateLimiter(1,1,2);
        assertTrue(limiter.allow("a","api",0));assertTrue(limiter.allow("b","api",0));
        assertFalse(limiter.allow("c","api",1));assertFalse(limiter.allow("a","api",1));
        assertTrue(limiter.allow("c","api",60000));assertEquals(2,limiter.rejected());
    }
    @Test void rejectsInvalidConfiguration(){assertThrows(IllegalArgumentException.class,()->new RequestRateLimiter(0,1,2));}
}
