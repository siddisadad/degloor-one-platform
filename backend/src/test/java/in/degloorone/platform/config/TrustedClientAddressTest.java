package in.degloorone.platform.config;

import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.List;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TrustedClientAddressTest {
    private HttpServletRequest request(String peer, String... values) {
        return (HttpServletRequest) Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class<?>[]{HttpServletRequest.class}, (proxy,method,args) -> switch(method.getName()) {
                case "getRemoteAddr" -> peer;
                case "getHeaders" -> Collections.enumeration(List.of(values));
                default -> throw new UnsupportedOperationException(method.getName());
            });
    }
    @Test void trustsOnlyExactConfiguredPeer() {
        var resolver = new TrustedClientAddress("172.30.42.2");
        assertEquals("192.0.2.10", resolver.resolve(request("172.30.42.2","192.0.2.10")));
        assertEquals("172.30.42.3", resolver.resolve(request("172.30.42.3","192.0.2.10")));
        assertEquals("172.30.42.2", new TrustedClientAddress("").resolve(request("172.30.42.2","192.0.2.10")));
    }
    @Test void rejectsMalformedAndDuplicateForwardingValues() {
        var resolver = new TrustedClientAddress("172.30.42.2");
        for (String malformed : List.of("example.com","192.0.2.1,192.0.2.2","192.0.2.2:10","012.0.0.1","300.2.2.2","fe80::1%eth0"))
            assertEquals("172.30.42.2", resolver.resolve(request("172.30.42.2",malformed)));
        assertEquals("172.30.42.2", resolver.resolve(request("172.30.42.2","192.0.2.1","192.0.2.2")));
        assertEquals("172.30.42.2", resolver.resolve(request("172.30.42.2")));
        assertEquals(TrustedClientAddress.literal("2001:db8::1"), resolver.resolve(request("172.30.42.2","2001:db8::1")));
        assertThrows(IllegalArgumentException.class, () -> new TrustedClientAddress("proxy.example.com"));
    }
}
