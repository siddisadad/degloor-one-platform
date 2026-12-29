package in.degloorone.platform.config;

import java.net.URI;
import java.net.URLDecoder;
import java.util.HashMap;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

/** Fail before creating application beans or applying Flyway migrations. */
public final class ProductionGuard implements ApplicationContextInitializer<ConfigurableApplicationContext> {
    @Override public void initialize(ConfigurableApplicationContext context) {
        validate(context.getEnvironment());
    }
    static void validate(Environment env) {
        if (!env.acceptsProfiles(Profiles.of("production"))) return;
        require(env.getProperty("spring.flyway.enabled", Boolean.class, true)
                && env.getProperty("spring.flyway.clean-disabled", Boolean.class, true)
                && env.getProperty("spring.flyway.user", "").isBlank()
                && env.getProperty("spring.flyway.password", "").isBlank()
                && env.getProperty("spring.flyway.url", "").isBlank()
                && "latest".equalsIgnoreCase(env.getProperty("spring.flyway.target", "latest"))
                && env.getProperty("spring.flyway.validate-on-migrate", Boolean.class, true)
                && !env.getProperty("spring.flyway.baseline-on-migrate", Boolean.class, false)
                && !env.getProperty("spring.flyway.out-of-order", Boolean.class, false)
                && !env.getProperty("spring.flyway.clean-on-validation-error", Boolean.class, false),
                "Flyway must validate all migrations against the restricted datasource, without baseline, out-of-order or clean");
        require(!env.getProperty("springdoc.api-docs.enabled", Boolean.class, false)
            && !env.getProperty("springdoc.swagger-ui.enabled", Boolean.class, false),
            "Swagger UI and OpenAPI documents must be disabled in production");
        require(validMysqlTlsUrl(env.getProperty("spring.datasource.url", "")),
                "Set a MySQL JDBC URL with sslMode=REQUIRED, VERIFY_CA or VERIFY_IDENTITY");
        require(!env.getProperty("spring.flyway.placeholders.demo-data-enabled", Boolean.class, false)
            && !env.getProperty("APP_DEMO_DATA_ENABLED", Boolean.class, false), "Demo listings must be disabled");
        require(!env.getProperty("app.payment-sandbox-enabled", Boolean.class, false)
            && env.getProperty("app.payment-sandbox-secret", "").isEmpty(), "Payment simulation must be disabled and its secret unset");
        require("none".equals(env.getProperty("server.forward-headers-strategy", "")), "Untrusted forwarded headers must stay disabled");
        require(validOrigin(env.getProperty("app.cors-origin", "")), "Set APP_CORS_ORIGIN to a single public HTTPS origin");
        String dbUser = env.getProperty("spring.datasource.username", "");
        String password = env.getProperty("spring.datasource.password", "");
        require(dbUser.matches("[a-z][a-z0-9_]{2,62}") && !Set.of("postgres", "root", "admin").contains(dbUser), "Set a dedicated application database role");
        require(secret(password, 32), "Set a distinct database password of at least 32 characters; no example values");
        require(TrustedClientAddress.literal(env.getProperty("app.trusted-proxy-ip", "")) != null, "Set APP_TRUSTED_PROXY_IP to the direct edge proxy IP");
        boolean provisioning = env.getProperty("app.provisioning-only", Boolean.class, false);
        String adminEmail = env.getProperty("app.admin-email", "");
        String adminPassword = env.getProperty("app.admin-password", "");
        if (provisioning) {
            require("127.0.0.1".equals(env.getProperty("server.address", "")), "Provisioning must bind to loopback only");
            require(adminEmail.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+") && adminEmail.length() <= 254, "Set the dedicated administrator email");
            require(secret(adminPassword, 20) && adminPassword.getBytes(StandardCharsets.UTF_8).length <= 72, "Set a unique administrator password (20+ characters, <=72 UTF-8 bytes)");
            require(!password.equals(adminPassword), "Database and administrator passwords must differ");
            require("SUPER_ADMIN".equals(env.getProperty("app.admin-role", "")), "Initial isolated provisioning requires SUPER_ADMIN");
        } else {
            require(adminEmail.isBlank() && adminPassword.isBlank(), "Remove bootstrap credentials from the serving production process");
        }
    }
    private static boolean secret(String value, int minimum) {
        String lower = value.toLowerCase(Locale.ROOT);
        return value.length() >= minimum && !value.isBlank() && !lower.contains("replace")
            && !lower.contains("example") && !lower.contains("ci-only") && !lower.contains("changeme");
    }
    static boolean validMysqlTlsUrl(String value) {
        // Require an explicit non-fallback SSL mode. The migration gate also verifies the
        // negotiated cipher on the actual JDBC connection before touching the schema.
        try {
            if (!value.startsWith("jdbc:mysql://")) return false;
            URI uri = URI.create(value.substring(5));
            if (uri.getHost() == null || uri.getUserInfo() != null || uri.getRawFragment() != null
                || uri.getRawPath() == null || !uri.getRawPath().matches("/[A-Za-z0-9]+")
                || uri.getRawQuery() == null) return false;
            var parameters = new HashMap<String,String>();
            for (String pair : uri.getRawQuery().split("&", -1)) {
                int equal = pair.indexOf('=');
                if (equal < 1) return false;
                String key = URLDecoder.decode(pair.substring(0, equal), StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
                String val = URLDecoder.decode(pair.substring(equal + 1), StandardCharsets.UTF_8);
                if (parameters.putIfAbsent(key, val) != null) return false;
            }
            if (parameters.keySet().stream().anyMatch(Set.of("usessl", "requiressl", "verifyservercertificate", "user", "password")::contains))
                return false;
            return Set.of("REQUIRED", "VERIFY_CA", "VERIFY_IDENTITY").contains(parameters.getOrDefault("sslmode", ""));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
    static boolean validOrigin(String value) {
        try {
            URI uri = URI.create(value);
            String host = uri.getHost();
            return "https".equals(uri.getScheme()) && host != null && host.contains(".")
                && host.matches("[A-Za-z0-9.-]+") && TrustedClientAddress.literal(host) == null
                && !host.toLowerCase(Locale.ROOT).endsWith(".localhost")
                && !host.toLowerCase(Locale.ROOT).endsWith(".invalid")
                && uri.getUserInfo() == null && uri.getRawQuery() == null && uri.getRawFragment() == null
                && (uri.getRawPath() == null || uri.getRawPath().isEmpty())
                && (uri.getPort() == -1 || uri.getPort() == 443);
        } catch (IllegalArgumentException e) { return false; }
    }
    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException("Production configuration rejected: " + message);
    }
}
