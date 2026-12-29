package in.degloorone.platform.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MapSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpMethod;
import org.springdoc.core.customizers.GlobalOpenApiCustomizer;
import org.springdoc.core.models.GroupedOpenApi;

@Configuration
@Profile("!production")
public class OpenApiConfig {
    static final String BEARER_AUTH = "bearerAuth";
    private static final String ERROR_SCHEMA = "PlatformApiError";
    private static final String ROOT = "in.degloorone.platform.";

    @Bean
    OpenAPI platformOpenApi() {
        return new OpenAPI()
            .info(new Info()
                .title("DEGLOOR ONE | Platform API")
                .version("1.0.0-rc.1")
                .description("""
                    DESHMUKH TECHNOLOGIES LLP — Everything Local. One App.

                    Development and staging reference. Sign in with POST /api/v1/auth/login, copy
                    only accessToken, then select Authorize and paste the token without the Bearer prefix.
                    The token is opaque (not a JWT). Administrator permissions and resource ownership
                    are enforced by the backend. Use synthetic data when testing.

                    Initial release: cash on delivery or cash on pickup. UPI sandbox endpoints are
                    local simulation only and return 503 when disabled; they never move real funds.
                    Swagger is intentionally unavailable in production.
                    """))
            // A relative origin keeps interactive requests on the backend serving the documentation.
            .servers(List.of(new Server().url("/").description("Current development or staging backend")))
            .components(new Components().addSecuritySchemes(BEARER_AUTH,new SecurityScheme()
                .type(SecurityScheme.Type.HTTP).scheme("bearer")
                .description("Paste accessToken from POST /api/v1/auth/login without the Bearer prefix. Never paste refreshToken.")));
    }

    // The global customizer runs on the default document AND each grouped document.
    @Bean
    GlobalOpenApiCustomizer securityAndErrors() {
        return api -> {
            if (api.getPaths()==null) return;
            // Filter the default document without a global springdoc.paths-to-match
            // property, which would override every module's own path selection.
            api.getPaths().keySet().removeIf(path -> !path.startsWith("/api/v1/"));
            // Add the schema after Springdoc has cloned the base OpenAPI model and
            // resolved controller types, so it cannot discard an as-yet unused schema.
            if (api.getComponents()==null) api.setComponents(new Components());
            api.getComponents().addSchemas(ERROR_SCHEMA,new ObjectSchema()
                .addProperty("code",new StringSchema().example("UNAUTHORIZED"))
                .addProperty("message",new StringSchema().example("Sign in required"))
                .addProperty("traceId",new StringSchema().format("uuid"))
                .addProperty("fieldErrors",new MapSchema().additionalProperties(new StringSchema())));
            api.getPaths().forEach((path,pathItem) -> pathItem.readOperationsMap().forEach((method,operation) -> {
                boolean publicApi=ApiAccessRules.isPublic(path,HttpMethod.valueOf(method.name()));
                if (!publicApi) {
                    operation.setSecurity(List.of(new SecurityRequirement().addList(BEARER_AUTH)));
                    error(operation,"401","Missing, invalid or expired access token");
                    error(operation,"403","Insufficient role or resource permission");
                } else operation.setSecurity(List.of());
                if (ApiAccessRules.isAdmin(path)) operation.addExtension("x-required-roles",List.of("ADMIN","SUPER_ADMIN"));
                if (path.equals("/api/v1/payments/webhook")) error(operation,"401","Missing, invalid or expired sandbox signature");
                if (path.equals("/api/v1/payments/create") || path.startsWith("/api/v1/payments/sandbox/") || path.equals("/api/v1/payments/webhook"))
                    error(operation,"503","Local payment sandbox is disabled");
                error(operation,"400","Invalid request data or validation failure");
                error(operation,"429","Request rate limit exceeded");
            }));
        };
    }

    private static void error(Operation operation,String code,String description) {
        if (operation.getResponses()==null) operation.setResponses(new ApiResponses());
        operation.getResponses().putIfAbsent(code,new ApiResponse().description(description)
            .content(new Content().addMediaType("application/json",new MediaType()
                .schema(new Schema<>().$ref("#/components/schemas/"+ERROR_SCHEMA)))));
    }

    private static GroupedOpenApi module(String id,String label,String... packages) {
        return GroupedOpenApi.builder().group(id).displayName(label).pathsToMatch("/api/v1/**")
            .pathsToExclude(ApiAccessRules.ADMIN)
            .packagesToScan(java.util.Arrays.stream(packages).map(p->ROOT+p).toArray(String[]::new)).build();
    }
    @Bean GroupedOpenApi accountApi(){return module("01-account","01 Authentication & account","auth","profile");}
    @Bean GroupedOpenApi directoryApi(){return module("02-directory","02 Businesses & product catalogue","business","catalog");}
    @Bean GroupedOpenApi commerceApi(){return module("03-commerce","03 Orders, payments & delivery","marketplace","payment","delivery");}
    @Bean GroupedOpenApi servicesApi(){return module("04-services","04 Services & reviews","services","reviews");}
    @Bean GroupedOpenApi jobsApi(){return module("05-jobs","05 Employment & jobs","jobs");}
    @Bean GroupedOpenApi growthApi(){return module("06-growth","06 Offers & business growth","growth");}
    @Bean GroupedOpenApi supportApi(){return module("07-support","07 Notifications, support & platform notice","notifications","support","admin");}
    @Bean GroupedOpenApi adminApi(){return GroupedOpenApi.builder().group("08-admin").displayName("08 Administration")
        .pathsToMatch(ApiAccessRules.ADMIN).build();}
}
