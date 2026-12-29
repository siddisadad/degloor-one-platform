package in.degloorone.platform.config;

import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.Paths;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import static org.junit.jupiter.api.Assertions.*;

class OpenApiConfigTest {
    @Test void sharedAccessRulesDistinguishPublicAndProtectedRoutes() {
        assertTrue(ApiAccessRules.isPublic("/api/v1/auth/login",HttpMethod.POST));
        assertTrue(ApiAccessRules.isPublic("/api/v1/businesses/{id}",HttpMethod.GET));
        assertFalse(ApiAccessRules.isPublic("/api/v1/businesses/mine",HttpMethod.GET));
        assertFalse(ApiAccessRules.isPublic("/api/v1/businesses/{id}",HttpMethod.PUT));
        assertFalse(ApiAccessRules.isPublic("/api/v1/admin/payments",HttpMethod.GET));
        assertTrue(ApiAccessRules.isAdmin("/api/v1/admin/payments"));
    }

    @Test void documentHasOpaqueBearerAndOperationLevelSecurity() {
        OpenApiConfig config=new OpenApiConfig();
        var publicLogin=new Operation();
        var privateAccount=new Operation();
        var admin=new Operation();
        var webhook=new Operation();
        var api=config.platformOpenApi().paths(new Paths()
            .addPathItem("/api/v1/auth/login",new PathItem().post(publicLogin))
            .addPathItem("/api/v1/users/me",new PathItem().get(privateAccount))
            .addPathItem("/api/v1/admin/payments",new PathItem().get(admin))
            .addPathItem("/api/v1/payments/webhook",new PathItem().post(webhook)));
        config.securityAndErrors().customise(api);
        assertEquals("bearer",api.getComponents().getSecuritySchemes().get("bearerAuth").getScheme());
        assertNull(api.getComponents().getSecuritySchemes().get("bearerAuth").getBearerFormat());
        assertEquals("/",api.getServers().getFirst().getUrl());
        assertTrue(publicLogin.getSecurity().isEmpty());
        assertTrue(privateAccount.getSecurity().getFirst().containsKey("bearerAuth"));
        assertNotNull(admin.getExtensions().get("x-required-roles"));
        assertTrue(webhook.getSecurity().isEmpty());
        assertNotNull(webhook.getResponses().get("503"));
        assertNotNull(privateAccount.getResponses().get("401"));
        assertNotNull(publicLogin.getResponses().get("429"));
        assertNotNull(api.getComponents().getSchemas().get("PlatformApiError"));
    }
}
