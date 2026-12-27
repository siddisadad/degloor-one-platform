package in.degloorone.platform.config;

import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.core.annotation.Order;
import java.util.List;
import org.flywaydb.core.api.MigrationVersion;

/** Check database privileges before Flyway runs; require initial admin before readiness. */
@Configuration
@Profile("production")
public class ProductionDatabaseGate {
    @Bean FlywayMigrationStrategy restrictedMigration() {
        return flyway -> {
            JdbcTemplate db = new JdbcTemplate(flyway.getConfiguration().getDataSource());
            requireTls(db);
            String schema = db.queryForObject("SELECT DATABASE()", String.class);
            requireRestrictedGrants(schema, db.queryForList("SHOW GRANTS FOR CURRENT_USER()", String.class));
            var current = flyway.info().current();
            if (current != null && current.getVersion() != null
                    && current.getVersion().compareTo(MigrationVersion.fromVersion("10")) >= 0) {
                // Fail before V11/V12 DDL if the existing data is financially inconsistent
                // or contains development records. MySQL DDL is not transactional.
                requireProductionData(db);
                if (current.getVersion().compareTo(MigrationVersion.fromVersion("12")) < 0)
                    requireUpgradeUniqueness(db);
            }
            flyway.migrate();
            requireProductionData(db);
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
    static void requireTls(JdbcTemplate db) {
        String cipher = db.queryForObject("SHOW SESSION STATUS LIKE 'Ssl_cipher'",
                (rs, row) -> rs.getString(2));
        if (cipher == null || cipher.isBlank())
            throw new IllegalStateException("Production database connection must negotiate TLS");
    }

    static void requireUpgradeUniqueness(JdbcTemplate db) {
        Boolean duplicates = db.queryForObject("""
            SELECT EXISTS(SELECT user_id FROM addresses WHERE is_default GROUP BY user_id HAVING COUNT(*)>1)
                OR EXISTS(SELECT business_id FROM featured_placements WHERE product_id IS NULL GROUP BY business_id HAVING COUNT(*)>1)
                OR EXISTS(SELECT business_id,LOWER(sku) FROM products WHERE sku IS NOT NULL GROUP BY business_id,LOWER(sku) HAVING COUNT(*)>1)
                OR EXISTS(SELECT business_id,LOWER(variant_group),LOWER(variant_label) FROM products WHERE variant_group<>''
                    GROUP BY business_id,LOWER(variant_group),LOWER(variant_label) HAVING COUNT(*)>1)
                OR EXISTS(SELECT order_id,status FROM payment_attempts WHERE status IN ('PENDING','SUCCESS')
                    GROUP BY order_id,status HAVING COUNT(*)>1)
                OR EXISTS(SELECT partner_id FROM deliveries WHERE partner_id IS NOT NULL AND status IN ('ASSIGNED','ACCEPTED','PICKED_UP','IN_TRANSIT')
                    GROUP BY partner_id HAVING COUNT(*)>1)
            """, Boolean.class);
        if (Boolean.TRUE.equals(duplicates))
            throw new IllegalStateException("Legacy data contains duplicate workflow keys; review records before V11/V12 migration");
    }

    static void requireProductionData(JdbcTemplate db) {
        Boolean badMoney = db.queryForObject("""
            SELECT EXISTS(
                SELECT 1 FROM orders o LEFT JOIN payments p ON p.order_id=o.id
                WHERE p.order_id IS NULL
                   OR o.discount_amount < 0 OR o.discount_amount > o.subtotal OR o.delivery_fee < 0
                   OR (o.total IS NOT NULL AND o.total <> o.subtotal-o.discount_amount+o.delivery_fee)
                   OR p.amount <> o.subtotal-o.discount_amount+o.delivery_fee
            )
            """, Boolean.class);
        if (Boolean.TRUE.equals(badMoney))
            throw new IllegalStateException("Order/payment reconciliation failed; review the database before migration or serving");
        Boolean demo = db.queryForObject("""
            SELECT EXISTS(SELECT 1 FROM businesses WHERE is_demo)
                OR EXISTS(SELECT 1 FROM service_providers WHERE is_demo)
                OR EXISTS(SELECT 1 FROM employer_profiles WHERE is_demo)
            """, Boolean.class);
        if (Boolean.TRUE.equals(demo))
            throw new IllegalStateException("Production database contains demo listings; remove via a reviewed data migration or use a clean production database");
        Boolean sandbox = db.queryForObject("""
            SELECT EXISTS(SELECT 1 FROM payments WHERE method='UPI_SANDBOX')
                OR EXISTS(SELECT 1 FROM payment_attempts WHERE provider='LOCAL_SANDBOX')
            """, Boolean.class);
        if (Boolean.TRUE.equals(sandbox))
            throw new IllegalStateException("Production database contains sandbox payment records; use a clean or reviewed production data set");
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
