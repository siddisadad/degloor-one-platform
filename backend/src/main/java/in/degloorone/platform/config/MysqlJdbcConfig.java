package in.degloorone.platform.config;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementSetter;

/** Keep CHAR UUIDs and UTC DATETIME values consistent at the JDBC boundary. */
@Configuration
public class MysqlJdbcConfig {
    static Object[] parameters(Object[] values) {
        if (values == null) return null;
        return Arrays.stream(values).map(v -> {
            if (v instanceof UUID id) return id.toString();
            if (v instanceof OffsetDateTime time) return time.withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
            return v;
        }).toArray();
    }

    @Bean JdbcTemplate jdbcTemplate(DataSource dataSource) {
        return new JdbcTemplate(dataSource) {
            @Override protected PreparedStatementSetter newArgPreparedStatementSetter(Object[] args) {
                return super.newArgPreparedStatementSetter(parameters(args));
            }
            @Override protected PreparedStatementSetter newArgTypePreparedStatementSetter(Object[] args, int[] types) {
                return super.newArgTypePreparedStatementSetter(parameters(args), types);
            }
        };
    }

    public static OffsetDateTime utc(ResultSet row, String column) throws SQLException {
        LocalDateTime time = row.getObject(column, LocalDateTime.class);
        return time == null ? null : time.atOffset(ZoneOffset.UTC);
    }

    public static OffsetDateTime utc(ResultSet row, int column) throws SQLException {
        LocalDateTime time = row.getObject(column, LocalDateTime.class);
        return time == null ? null : time.atOffset(ZoneOffset.UTC);
    }
}
