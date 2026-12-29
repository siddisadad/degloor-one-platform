package in.degloorone.platform.config;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import static org.junit.jupiter.api.Assertions.*;

class ProductionGuardTest {
    private StandardEnvironment config(Map<String,Object> changes) {
        var values = new HashMap<String,Object>(Map.of(
            "app.cors-origin","https://launch.degloorone.example.com",
            "spring.datasource.username","degloorone_app",
            "spring.datasource.url","jdbc:mysql://db:3306/degloorone?sslMode=REQUIRED",
            "spring.datasource.password","test_5I8qZBxSTyd9nr2y1MZ4R9v94S0",
            "app.trusted-proxy-ip","172.30.42.2",
            "server.forward-headers-strategy","none",
            "app.admin-role","ADMIN"
        ));
        values.putAll(changes);
        var env = new StandardEnvironment();
        env.getPropertySources().addFirst(new MapPropertySource("test", values));
        env.setActiveProfiles("production");
        return env;
    }
    @Test void validProductionAndDevelopment() {
        assertDoesNotThrow(() -> ProductionGuard.validate(config(Map.of())));
        var dev = config(Map.of("app.payment-sandbox-enabled",true));
        dev.setActiveProfiles("development");
        assertDoesNotThrow(() -> ProductionGuard.validate(dev));
    }
    @Test void prohibitsSandboxAndStoredBootstrapSecrets() {
        for (var values : java.util.List.<Map<String,Object>>of(
            Map.of("app.payment-sandbox-enabled", true),
            Map.of("springdoc.api-docs.enabled", true),
            Map.of("springdoc.swagger-ui.enabled", true),
            Map.of("spring.flyway.placeholders.demo-data-enabled", true),
            Map.of("app.payment-sandbox-secret", "test-secret"),
            Map.of("app.admin-email","admin@example.invalid"),
            Map.of("app.admin-password","test-bootstrap-password")
        )) assertThrows(IllegalStateException.class, () -> ProductionGuard.validate(config(values)));
    }
    @Test void rejectsInsecureOriginAndDatabaseConfiguration() {
        for (String origin : java.util.List.of("*","http://degloorone.com","https://localhost","https://127.0.0.1",
                "https://user:password@degloorone.com","https://degloorone.com/path","https://degloorone.com?x=1",
                "https://degloorone.com:8443","https://degloorone.com/"))
            assertFalse(ProductionGuard.validOrigin(origin), origin);
        for (var bad : java.util.List.<Map<String,Object>>of(
            Map.of("app.cors-origin","*"),Map.of("spring.datasource.username","postgres"),
            Map.of("spring.datasource.password","short"),Map.of("app.trusted-proxy-ip","proxy.example.com"),
            Map.of("server.forward-headers-strategy","native"), Map.of("spring.flyway.enabled",false),
            Map.of("spring.flyway.clean-disabled",false), Map.of("spring.flyway.user","postgres"),
            Map.of("spring.flyway.target","10"), Map.of("spring.flyway.validate-on-migrate",false),
            Map.of("spring.flyway.baseline-on-migrate",true), Map.of("spring.flyway.out-of-order",true),
            Map.of("spring.datasource.url","jdbc:mysql://db:3306/degloorone?sslMode=DISABLED")
        )) assertThrows(IllegalStateException.class, () -> ProductionGuard.validate(config(bad)));
    }
    @Test void databaseTlsModeMustBeExplicitAndNonFallback() {
        for (String mode : java.util.List.of("REQUIRED","VERIFY_CA","VERIFY_IDENTITY"))
            assertTrue(ProductionGuard.validMysqlTlsUrl("jdbc:mysql://db:3306/degloorone?sslMode="+mode+"&connectionTimeZone=UTC"));
        for (String url : java.util.List.of("jdbc:mysql://db:3306/degloorone",
                "jdbc:mysql://db:3306/degloorone?sslMode=PREFERRED",
                "jdbc:mysql://db:3306/degloorone?sslMode=REQUIRED&sslmode=DISABLED",
                "jdbc:mysql://db:3306/degloorone?sslMode=REQUIRED&useSSL=false",
                "jdbc:mysql://user:pass@db:3306/degloorone?sslMode=REQUIRED",
                "jdbc:postgresql://db:5432/degloorone?sslMode=REQUIRED"))
            assertFalse(ProductionGuard.validMysqlTlsUrl(url), url);
    }
    @Test void oneTimeProvisioningMustBindLoopbackWithIndependentCredentials() {
        var setup = new HashMap<String,Object>(Map.of(
            "app.provisioning-only",true,"server.address","127.0.0.1",
            "app.admin-email","admin@example.invalid","app.admin-password","Synthetic_admin_test_pw_4928",
            "app.admin-role","SUPER_ADMIN"));
        assertDoesNotThrow(() -> ProductionGuard.validate(config(setup)));
        setup.put("server.address","0.0.0.0");
        assertThrows(IllegalStateException.class, () -> ProductionGuard.validate(config(setup)));
        setup.put("server.address","127.0.0.1");
        setup.put("app.admin-role","ADMIN");
        assertThrows(IllegalStateException.class, () -> ProductionGuard.validate(config(setup)));
    }
}
