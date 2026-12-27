package in.degloorone.platform.config;

import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.core.annotation.Order;
import java.util.List;

/** Check database privileges before Flyway runs; require initial admin before readiness. */
@Configuration
@Profile("production")
public class ProductionDatabaseGate {
    @Bean FlywayMigrationStrategy restrictedMigration() {
        return flyway -> {
            JdbcTemplate db = new JdbcTemplate(flyway.getConfiguration().getDataSource());
            String schema = db.queryForObject("SELECT DATABASE()", String.class);
            requireRestrictedGrants(schema, db.queryForList("SHOW GRANTS FOR CURRENT_USER()", String.class));
            flyway.migrate();
        };
    }
    static void requireRestrictedGrants(String schema, List<String> grants) {
        if (schema == null || !schema.matches("[A-Za-z0-9]+") || grants.isEmpty())
            throw new IllegalStateException("A dedicated application schema is required");
        boolean scoped = false;
        for (String grant : grants) {
            if (grant.contains("WITH GRANT OPTION") || grant.contains("WITH ADMIN OPTION"))
                throw new IllegalStateException("Application account cannot delegate database privileges");
            if (grant.startsWith("GRANT USAGE ON *.* TO ")) continue;
            if (grant.startsWith("GRANT ") && grant.contains(" ON `" + schema + "`.* TO ")) {
                scoped = true;
                continue;
            }
            throw new IllegalStateException("Application account has privileges outside its own schema or an unverified role");
        }
        if (!scoped) throw new IllegalStateException("Application account needs schema-scoped privileges");
    }
    @Bean @Order(2) ApplicationRunner initialAdministrator(JdbcTemplate db) {
        return args -> {
            Boolean demo = db.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM businesses WHERE is_demo)
                    OR EXISTS(SELECT 1 FROM service_providers WHERE is_demo)
                    OR EXISTS(SELECT 1 FROM employer_profiles WHERE is_demo)
                """, Boolean.class);
            if (Boolean.TRUE.equals(demo))
                throw new IllegalStateException("Production database contains demo listings; remove via a reviewed data migration or use a clean production database");
            Boolean present = db.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM users u JOIN user_roles r ON r.user_id=u.id
                    WHERE u.active AND r.role_name='SUPER_ADMIN')
                """, Boolean.class);
            if (!Boolean.TRUE.equals(present))
                throw new IllegalStateException("Provision an initial active super administrator in isolation before serving");
        };
    }
}
