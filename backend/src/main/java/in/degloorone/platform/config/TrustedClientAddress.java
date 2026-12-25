package in.degloorone.platform.config;

import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.util.Collections;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Only a directly connected, explicitly configured gateway can supply the canonical peer IP. */
@Component
public final class TrustedClientAddress {
    static final String HEADER = "X-Degloor-Client-IP";
    private final String proxy;
    public TrustedClientAddress(@Value("${app.trusted-proxy-ip:}") String configuredProxy) {
        proxy = configuredProxy.isBlank() ? null : literal(configuredProxy);
        if (!configuredProxy.isBlank() && proxy == null) throw new IllegalArgumentException("Invalid trusted proxy IP");
    }
    String resolve(HttpServletRequest request) {
        String peer = literal(request.getRemoteAddr());
        if (peer == null) return "unknown";
        if (proxy == null || !proxy.equals(peer)) return peer;
        var headers = Collections.list(request.getHeaders(HEADER));
        if (headers.size() != 1) return peer;
        String supplied = literal(headers.getFirst());
        return supplied == null ? peer : supplied;
    }
    static String literal(String value) {
        if (value == null || value.isEmpty() || value.length() > 45) return null;
        // The character and structural checks exclude hostnames, lists, ports, zone identifiers and DNS.
        if (value.contains(":")) {
            if (!value.matches("[0-9A-Fa-f:.]+")) return null;
        } else {
            if (!value.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}")) return null;
            for (String part : value.split("\\.")) {
                if (Integer.parseInt(part) > 255 || (part.length() > 1 && part.startsWith("0"))) return null;
            }
        }
        try { return InetAddress.getByName(value).getHostAddress(); }
        catch (Exception e) { return null; }
    }
}
