package in.degloorone.platform.jobs;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static in.degloorone.platform.jobs.JobController.ApplicationStatus.*;
import static in.degloorone.platform.jobs.JobController.JobStatus.*;
class EmploymentServiceTest {
    @Test void jobDiscoveryBindsCityAsCharacterId(){
        var db=new CapturingJdbcTemplate();
        var city=UUID.fromString("10000000-0000-4000-8000-000000000001");

        new EmploymentService(db,new ObjectMapper(),null).discover("",city,"",null,0,20);

        assertEquals(city.toString(),db.arguments[1]);
        assertEquals(city.toString(),db.arguments[2]);
    }

    @Test void employerCannotSkipShortlistingOrReopenTerminalApplication(){
        assertTrue(EmploymentService.allowed(APPLIED,SHORTLISTED,false,false));
        assertFalse(EmploymentService.allowed(APPLIED,HIRED,false,false));
        assertTrue(EmploymentService.allowed(SHORTLISTED,INTERVIEW,false,false));
        assertTrue(EmploymentService.allowed(INTERVIEW,HIRED,false,false));
        assertFalse(EmploymentService.allowed(WITHDRAWN,SHORTLISTED,false,false));
        assertFalse(EmploymentService.allowed(HIRED,WITHDRAWN,true,false));
    }
    @Test void candidateCanOnlyWithdrawAndRemovedJobFreezesRecruitment(){
        assertTrue(EmploymentService.allowed(SHORTLISTED,WITHDRAWN,true,true));
        assertFalse(EmploymentService.allowed(SHORTLISTED,HIRED,true,false));
        assertFalse(EmploymentService.allowed(INTERVIEW,HIRED,false,true));
        assertTrue(EmploymentService.allowed(INTERVIEW,in.degloorone.platform.jobs.JobController.ApplicationStatus.REJECTED,false,true));
        assertTrue(EmploymentService.editable(DRAFT));
        assertFalse(EmploymentService.editable(PUBLISHED));
    }

    private static final class CapturingJdbcTemplate extends JdbcTemplate {
        private Object[] arguments;

        @Override public <T> List<T> query(String sql,RowMapper<T> mapper,Object... args){
            arguments=args;
            return List.of();
        }
    }
}
