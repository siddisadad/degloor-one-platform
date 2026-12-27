package in.degloorone.platform.config;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DataAccessException;
import java.sql.SQLException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.math.BigDecimal;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Opt-in integration test. Writes synthetic data only to a dedicated, empty loopback schema. */
class MysqlUpgradeTest {
    private static final String CITY = "10000000-0000-4000-8000-000000000001";
    private static final String USER = "91000000-0000-4000-8000-000000000001";
    private static final String BUSINESS = "91000000-0000-4000-8000-000000000002";
    private static final String PRODUCT = "91000000-0000-4000-8000-000000000003";
    private static final String ORDER = "91000000-0000-4000-8000-000000000004";
    private static final String OTHER_ORDER = "91000000-0000-4000-8000-000000000005";
    private static final String ADDRESS = "91000000-0000-4000-8000-000000000006";
    private static final String FEATURE = "91000000-0000-4000-8000-000000000007";

    @Test void populatedV10UpgradePreservesMoneyAndStopsUnsafeProductionData() {
        String url = System.getenv("DEGLOOR_UPGRADE_JDBC_URL");
        assumeTrue(url != null && !url.isBlank(), "Explicit disposable MySQL upgrade fixture not configured");
        assertTrue(url.matches("jdbc:mysql://127\\.0\\.0\\.1:[0-9]{1,5}/deglooroneupgrade[0-9]*\\?sslMode=REQUIRED"),
                "Use only a dedicated loopback deglooroneupgrade schema with explicit TLS");
        String user = System.getenv("DEGLOOR_UPGRADE_DB_USER");
        String password = System.getenv("DEGLOOR_UPGRADE_DB_PASSWORD");
        assertNotNull(user);
        assertNotNull(password);
        assertFalse(password.isBlank());
        var source = new DriverManagerDataSource(url, user, password);
        var db = new JdbcTemplate(source);
        assertTrue(db.queryForObject("SELECT VERSION()", String.class).startsWith("8.4."));
        assertEquals(0L, db.queryForObject("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE()", Long.class),
                "Refusing to write fixtures into a populated database");
        ProductionDatabaseGate.requireTls(db);
        String schema = db.queryForObject("SELECT DATABASE()", String.class);
        ProductionDatabaseGate.requireRestrictedGrants(schema, db.queryForList("SHOW GRANTS FOR CURRENT_USER()", String.class));

        Flyway.configure().dataSource(source).placeholders(Map.of("demo-data-enabled","false"))
                .target(MigrationVersion.fromVersion("10")).load().migrate();
        seed(db);
        var flyway = Flyway.configure().dataSource(source).placeholders(Map.of("demo-data-enabled","false")).load();
        assertEquals("10", flyway.info().current().getVersion().getVersion());

        // A payment discrepancy blocks before a nontransactional DDL migration is attempted.
        db.update("UPDATE payments SET amount=1 WHERE order_id=?", ORDER);
        var gate = new ProductionDatabaseGate().restrictedMigration();
        assertThrows(IllegalStateException.class, () -> gate.migrate(flyway));
        assertEquals("10", flyway.info().current().getVersion().getVersion());
        assertNull(db.queryForObject("SELECT total FROM orders WHERE id=?", BigDecimal.class, ORDER));
        db.update("UPDATE payments SET amount=95 WHERE order_id=?", ORDER);
        // Duplicate legacy defaults also fail before any V11 DDL.
        String duplicate = "91000000-0000-4000-8000-000000000008";
        db.update("""
            INSERT INTO addresses(id,user_id,city_id,label,recipient_name,phone,line1,area,postal_code,is_default)
            VALUES (?,?,?,'Legacy duplicate','Fixture customer','9999999999','Synthetic','Fixture','431717',true)
            """, duplicate,USER,CITY);
        assertThrows(IllegalStateException.class, () -> gate.migrate(flyway));
        assertEquals("10", flyway.info().current().getVersion().getVersion());
        assertEquals(2L, db.queryForObject("SELECT COUNT(*) FROM addresses WHERE user_id=?",Long.class,USER));
        db.update("UPDATE addresses SET is_default=false WHERE id=?", duplicate);

        gate.migrate(flyway);
        flyway.validate();
        assertEquals("12", flyway.info().current().getVersion().getVersion());
        assertEquals(2L, db.queryForObject("SELECT COUNT(*) FROM orders", Long.class));
        assertEquals(new BigDecimal("95.00"), db.queryForObject("SELECT total FROM orders WHERE id=?", BigDecimal.class, ORDER));
        assertEquals(new BigDecimal("55.00"), db.queryForObject("SELECT total FROM orders WHERE id=?", BigDecimal.class, OTHER_ORDER));
        assertEquals(new BigDecimal("95.00"), db.queryForObject("SELECT amount FROM payments WHERE order_id=?", BigDecimal.class, ORDER));
        assertEquals(1L, db.queryForObject("SELECT COUNT(*) FROM order_items WHERE order_id=?", Long.class, ORDER));
        assertEquals(1L, db.queryForObject("SELECT COUNT(*) FROM order_status_history WHERE order_id=?", Long.class, ORDER));
        assertEquals(2L, db.queryForObject("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name IN ('delivery_status_history','service_request_history')", Long.class));

        var constraint = assertThrows(DataAccessException.class, () -> db.update("UPDATE orders SET total=1 WHERE id=?", ORDER));
        assertInstanceOf(SQLException.class, constraint.getMostSpecificCause());
        assertEquals(3819, ((SQLException)constraint.getMostSpecificCause()).getErrorCode(), "MySQL rejected the total check constraint");
        assertEquals(new BigDecimal("95.00"), db.queryForObject("SELECT total FROM orders WHERE id=?", BigDecimal.class, ORDER));
        assertThrows(DataIntegrityViolationException.class, () -> db.update("""
            INSERT INTO addresses(id,user_id,city_id,label,recipient_name,phone,line1,area,postal_code,is_default)
            VALUES (UUID(),?,?,'Duplicate','Fixture customer','9999999999','Synthetic','Fixture','431717',true)
            """, USER,CITY));
        assertThrows(DataIntegrityViolationException.class, () -> db.update("""
            INSERT INTO featured_placements(id,business_id,starts_at,ends_at)
            VALUES (UUID(),?,UTC_TIMESTAMP(),DATE_ADD(UTC_TIMESTAMP(),INTERVAL 1 DAY))
            """, BUSINESS));
        assertThrows(DataIntegrityViolationException.class, () -> db.update("""
            INSERT INTO products(id,business_id,name,category,price,sku)
            VALUES (UUID(),?,'Duplicate SKU','Fixture',100,'fixture-sku')
            """, BUSINESS));
        ProductionDatabaseGate.requireProductionData(db);
        db.update("UPDATE payments SET method='UPI_SANDBOX' WHERE order_id=?", ORDER);
        assertThrows(IllegalStateException.class, () -> ProductionDatabaseGate.requireProductionData(db));
        db.update("UPDATE payments SET method='CASH_ON_DELIVERY' WHERE order_id=?", ORDER);
        db.update("UPDATE businesses SET is_demo=true WHERE id=?", BUSINESS);
        assertThrows(IllegalStateException.class, () -> ProductionDatabaseGate.requireProductionData(db));
        db.update("UPDATE businesses SET is_demo=false WHERE id=?", BUSINESS);
        assertDoesNotThrow(() -> ProductionDatabaseGate.requireProductionData(db));

        var plaintext = new JdbcTemplate(new DriverManagerDataSource(url.replace("sslMode=REQUIRED","sslMode=DISABLED&allowPublicKeyRetrieval=true"), user,password));
        assertThrows(IllegalStateException.class, () -> ProductionDatabaseGate.requireTls(plaintext));
    }

    private void seed(JdbcTemplate db) {
        db.update("INSERT INTO users(id,email,display_name,password_hash) VALUES (?,'upgrade-fixture@example.invalid','Fixture customer','!')", USER);
        db.update("""
            INSERT INTO businesses(id,owner_id,city_id,name,category,area,address,status)
            VALUES (?,?,?,'Fixture Store','Fixture','Fixture','Synthetic address','APPROVED')
            """, BUSINESS,USER,CITY);
        db.update("INSERT INTO products(id,business_id,name,category,price,sku) VALUES (?,?,'Fixture product','Fixture',100,'FIXTURE-SKU')", PRODUCT,BUSINESS);
        db.update("""
            INSERT INTO addresses(id,user_id,city_id,label,recipient_name,phone,line1,area,postal_code,is_default)
            VALUES (?,?,?,'Fixture','Fixture customer','9999999999','Synthetic','Fixture','431717',true)
            """, ADDRESS,USER,CITY);
        db.update("INSERT INTO featured_placements(id,business_id,starts_at,ends_at) VALUES (?,?,UTC_TIMESTAMP(),DATE_ADD(UTC_TIMESTAMP(),INTERVAL 1 DAY))", FEATURE,BUSINESS);
        db.update("""
            INSERT INTO orders(id,customer_id,business_id,business_name,customer_name,fulfillment,address_snapshot,
              subtotal,status,idempotency_key,request_fingerprint,delivery_mode,delivery_fee,discount_amount,total)
            VALUES (?,?,?,'Fixture Store','Fixture customer','DELIVERY',JSON_OBJECT('area','Fixture'),100,'PLACED',UUID(),
              REPEAT('a',64),'BUSINESS_DELIVERY',15,20,NULL)
            """, ORDER,USER,BUSINESS);
        db.update("""
            INSERT INTO orders(id,customer_id,business_id,business_name,customer_name,fulfillment,
              subtotal,status,idempotency_key,request_fingerprint,delivery_mode,delivery_fee,discount_amount,total)
            VALUES (?,?,?,'Fixture Store','Fixture customer','PICKUP',55,'PLACED',UUID(),REPEAT('b',64),'PICKUP',0,0,55)
            """, OTHER_ORDER,USER,BUSINESS);
        db.update("INSERT INTO payments(order_id,method,status,amount) VALUES (?,'CASH_ON_DELIVERY','PENDING',95),(?,'CASH_ON_PICKUP','PENDING',55)", ORDER,OTHER_ORDER);
        db.update("INSERT INTO order_items(id,order_id,product_id,product_name,unit_price,quantity,reserved_stock) VALUES (UUID(),?,?,'Fixture product',100,1,false)", ORDER,PRODUCT);
        db.update("INSERT INTO order_status_history(id,order_id,actor_id,status) VALUES (UUID(),?,?,'PLACED')", ORDER,USER);
    }
}
