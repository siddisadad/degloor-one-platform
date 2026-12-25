package in.degloorone.platform.config;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.Set;
import java.util.UUID;
import org.slf4j.*;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Correlate server responses without logging bodies, URLs, queries, tokens, or client addresses. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestTelemetry extends OncePerRequestFilter {
    private static final Logger LOG = LoggerFactory.getLogger(RequestTelemetry.class);
    public static String traceId() {
        String id = MDC.get("traceId");
        return id == null ? UUID.randomUUID().toString() : id;
    }
    @Override protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getServletPath().startsWith("/api/");
    }
    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws ServletException, IOException {
        String id = UUID.randomUUID().toString();
        long start = System.nanoTime();
        MDC.put("traceId", id);
        response.setHeader("X-Request-ID", id);
        response.setHeader("Cache-Control", "no-store");
        boolean failed = false;
        try { chain.doFilter(request, response); }
        catch (ServletException | IOException | RuntimeException ex) {
            failed = true;
            throw ex;
        } finally {
            int status = failed ? 500 : response.getStatus();
            String method = Set.of("GET","POST","PUT","DELETE","OPTIONS","HEAD","PATCH").contains(request.getMethod())
                ? request.getMethod() : "OTHER";
            LOG.info("api_request traceId={} method={} status={} elapsedMs={}",
                id, method, status, (System.nanoTime() - start) / 1_000_000);
            MDC.remove("traceId");
        }
    }
}
