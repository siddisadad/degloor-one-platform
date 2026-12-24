package in.degloorone.platform.jobs;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static in.degloorone.platform.jobs.JobController.ApplicationStatus.*;
import static in.degloorone.platform.jobs.JobController.JobStatus.*;
class EmploymentServiceTest {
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
}
