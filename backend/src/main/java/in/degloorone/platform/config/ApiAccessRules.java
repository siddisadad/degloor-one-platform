package in.degloorone.platform.config;

import java.util.Arrays;
import org.springframework.http.HttpMethod;
import org.springframework.util.AntPathMatcher;

/** Shared rules for the security filter and the generated OpenAPI description. */
final class ApiAccessRules {
    private ApiAccessRules() {}
    static final String[] PUBLIC_POST = {
        "/api/v1/auth/register", "/api/v1/auth/login", "/api/v1/auth/refresh",
        "/api/v1/payments/webhook"
    };
    static final String[] PUBLIC_GET = {
        "/api/v1/businesses", "/api/v1/businesses/*", "/api/v1/businesses/*/products",
        "/api/v1/search", "/api/v1/cities", "/api/v1/products/*/image",
        "/api/v1/businesses/*/reviews", "/api/v1/services/categories",
        "/api/v1/services/providers", "/api/v1/services/providers/*",
        "/api/v1/services/providers/*/reviews", "/api/v1/jobs", "/api/v1/jobs/*",
        "/api/v1/offers", "/api/v1/featured", "/api/v1/subscription-plans",
        "/api/v1/platform/notice"
    };
    static final String[] DOCUMENTATION = {
        "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs", "/v3/api-docs/**",
        "/v3/api-docs.yaml", "/v3/api-docs.yaml/**"
    };
    static final String PRIVATE_BUSINESSES = "/api/v1/businesses/mine";
    static final String ADMIN = "/api/v1/admin/**";
    private static final AntPathMatcher PATHS = new AntPathMatcher();

    static boolean isPublic(String path, HttpMethod method) {
        if (HttpMethod.GET.equals(method) && PRIVATE_BUSINESSES.equals(path)) return false;
        if (HttpMethod.POST.equals(method)) return Arrays.asList(PUBLIC_POST).contains(path);
        return HttpMethod.GET.equals(method) && Arrays.stream(PUBLIC_GET).anyMatch(p -> PATHS.match(p,path));
    }
    static boolean isAdmin(String path) { return PATHS.match(ADMIN,path); }
}
