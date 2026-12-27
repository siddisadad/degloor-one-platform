package in.degloorone.platform.services;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static in.degloorone.platform.services.ServiceController.Status.*;

class ServiceMarketplaceTest {
    @Test void providerDiscoveryBindsCityAsCharacterId(){
        var db=new CapturingJdbcTemplate();
        var city=UUID.fromString("10000000-0000-4000-8000-000000000001");

        new ServiceMarketplace(db,new ObjectMapper(),null).discover("",city,null,"",false,0,0,20);

        assertEquals(city.toString(),db.arguments[0]);
        assertEquals(city.toString(),db.arguments[1]);
    }

    @Test void providerCannotConfirmCompletionAndCustomerCannotAccept(){
        assertTrue(ServiceMarketplace.allowed(REQUESTED,ACCEPTED,false));
        assertFalse(ServiceMarketplace.allowed(REQUESTED,ACCEPTED,true));
        assertTrue(ServiceMarketplace.allowed(ACCEPTED,IN_PROGRESS,false));
        assertTrue(ServiceMarketplace.allowed(IN_PROGRESS,AWAITING_CONFIRMATION,false));
        assertFalse(ServiceMarketplace.allowed(AWAITING_CONFIRMATION,COMPLETED,false));
        assertTrue(ServiceMarketplace.allowed(AWAITING_CONFIRMATION,COMPLETED,true));
    }
    @Test void cancellationAndTerminalStatesAreRestricted(){
        assertTrue(ServiceMarketplace.allowed(REQUESTED,CANCELLED,true));
        assertTrue(ServiceMarketplace.allowed(ACCEPTED,CANCELLED,true));
        assertFalse(ServiceMarketplace.allowed(IN_PROGRESS,CANCELLED,true));
        assertTrue(ServiceMarketplace.allowed(REQUESTED,DECLINED,false));
        assertFalse(ServiceMarketplace.allowed(COMPLETED,CANCELLED,true));
        assertFalse(ServiceMarketplace.allowed(CANCELLED,ACCEPTED,false));
    }

    private static final class CapturingJdbcTemplate extends JdbcTemplate {
        private Object[] arguments;

        @Override public <T> List<T> query(String sql,RowMapper<T> mapper,Object... args){
            arguments=args;
            return List.of();
        }
    }
}
