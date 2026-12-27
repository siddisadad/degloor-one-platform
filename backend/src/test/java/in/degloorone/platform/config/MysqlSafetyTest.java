package in.degloorone.platform.config;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MysqlSafetyTest {
    @Test void normalizesUuidAndOffsetTime() {
        UUID id=UUID.randomUUID();
        Object[] values=MysqlJdbcConfig.parameters(new Object[]{id,OffsetDateTime.parse("2026-12-27T17:00:00+05:30"),null,42});
        assertArrayEquals(new Object[]{id.toString(),LocalDateTime.parse("2026-12-27T11:30:00"),null,42},values);
    }

    @Test void acceptsOnlyDedicatedSchemaGrants() {
        var usage="GRANT USAGE ON *.* TO `app`@`%`";
        var scoped="GRANT ALL PRIVILEGES ON `degloorone`.* TO `app`@`%`";
        assertDoesNotThrow(()->ProductionDatabaseGate.requireRestrictedGrants("degloorone",List.of(usage,scoped)));
        for (String unsafe:List.of("GRANT ALL PRIVILEGES ON *.* TO `app`@`%`",
            "GRANT SELECT ON `other`.* TO `app`@`%`",
            scoped+" WITH GRANT OPTION","GRANT `admin_role`@`%` TO `app`@`%`")) {
            assertThrows(IllegalStateException.class,()->ProductionDatabaseGate.requireRestrictedGrants("degloorone",List.of(usage,scoped,unsafe)));
        }
    }
}
