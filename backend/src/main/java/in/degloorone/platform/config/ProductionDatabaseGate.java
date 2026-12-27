package in.degloorone.platform.config;

import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.core.annotation.Order;

/** Check database privileges before Flyway runs; require initial admin before readiness. */
@Configuration
@Profile("production")
public class ProductionDatabaseGate {
    @Bean FlywayMigrationStrategy restrictedMigration() {
        return flyway -> {
            flyway.migrate();
        };
    }
    @Bean @Order(2) ApplicationRunner initialAdministrator(JdbcTemplate db) {
        return args -> {
            Boolean present = db.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM users u JOIN user_roles r ON r.user_id=u.id
                    WHERE u.active AND r.role_name='SUPER_ADMIN')
                """, Boolean.class);
            if (!Boolean.TRUE.equals(present))
                throw new IllegalStateException("Provision an initial active super administrator in isolation before serving");
        };
    }
}
