package in.degloorone.platform.config;

import java.sql.SQLException;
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
            try (var connection = flyway.getConfiguration().getDataSource().getConnection();
                 var statement = connection.prepareStatement("""
                    SELECT NOT (rolsuper OR rolcreatedb OR rolcreaterole OR rolreplication OR rolbypassrls)
                      AND NOT EXISTS (
                        SELECT 1 FROM pg_roles r WHERE r.rolname <> current_user
                          AND pg_has_role(current_user, r.oid, 'MEMBER')
                          AND (r.rolsuper OR r.rolcreatedb OR r.rolcreaterole OR r.rolreplication OR r.rolbypassrls
                               OR r.rolname IN ('pg_read_all_data','pg_write_all_data','pg_execute_server_program','pg_read_server_files','pg_write_server_files'))
                      )
                      FROM pg_roles WHERE rolname = current_user
                    """);
                 var rows = statement.executeQuery()) {
                if (!rows.next() || !rows.getBoolean(1))
                    throw new IllegalStateException("Production requires a restricted PostgreSQL application role");
            } catch (SQLException e) {
                throw new IllegalStateException("Unable to validate the production database role", e);
            }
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
