package in.degloorone.platform.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.PathItem.HttpMethod;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.AntPathMatcher;
import org.springdoc.core.customizers.OpenApiCustomizer;

@Configuration
public class OpenApiConfig {
    private static final String BEARER_AUTH = "bearerAuth";
    private static final AntPathMatcher PATHS = new AntPathMatcher();
    private static final List<String> PUBLIC_GET_PATHS = List.of(
        "/api/v1/businesses", "/api/v1/businesses/*", "/api/v1/businesses/*/products",
        "/api/v1/search", "/api/v1/cities", "/api/v1/products/*/image",
        "/api/v1/businesses/*/reviews", "/api/v1/services/categories",
        "/api/v1/services/providers", "/api/v1/services/providers/*",
        "/api/v1/services/providers/*/reviews", "/api/v1/jobs",
        "/api/v1/jobs/*", "/api/v1/offers", "/api/v1/featured",
        "/api/v1/subscription-plans", "/api/v1/platform/notice"
    );

    @Bean
    OpenAPI platformOpenApi() {
        return new OpenAPI()
            .info(new Info()
                .title("Degloor One Platform API")
                .version("1.0.0-rc.1")
                .description("REST API for the Degloor One platform. Protected endpoints accept the opaque access token returned by POST /api/v1/auth/login as a Bearer token. Role and ownership checks are enforced by the server."))
            .components(new Components().addSecuritySchemes(BEARER_AUTH,
                new SecurityScheme()
                    .type(SecurityScheme.Type.HTTP)
                    .scheme("bearer")
                    .description("Paste the accessToken returned by POST /api/v1/auth/login. Do not include the 'Bearer ' prefix.")));
    }

    @Bean
    OpenApiCustomizer bearerSecurityForProtectedOperations() {
        return api -> api.getPaths().forEach((path, pathItem) ->
            pathItem.readOperationsMap().forEach((method, operation) -> {
                if (!isPublic(path, method))
                    operation.addSecurityItem(new SecurityRequirement().addList(BEARER_AUTH));
            }));
    }

    private boolean isPublic(String path, HttpMethod method) {
        if (method == HttpMethod.POST && List.of(
            "/api/v1/auth/register", "/api/v1/auth/login",
            "/api/v1/auth/refresh", "/api/v1/payments/webhook"
        ).contains(path))
            return true;
        if (method != HttpMethod.GET || path.equals("/api/v1/businesses/mine"))
            return false;
        return PUBLIC_GET_PATHS.stream().anyMatch(pattern -> PATHS.match(pattern, path));
    }
}
