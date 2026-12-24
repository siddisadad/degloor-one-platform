package in.degloorone.platform.jobs;

import in.degloorone.platform.auth.AuthService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1")
public class JobController {
    private final EmploymentService jobs;
    public JobController(EmploymentService jobs){this.jobs=jobs;}
    public enum Type { FULL_TIME, PART_TIME, CONTRACT, INTERNSHIP }
    public enum JobStatus { DRAFT, PENDING, PUBLISHED, REJECTED, CLOSED, REMOVED }
    public enum ApplicationStatus { APPLIED, SHORTLISTED, INTERVIEW, HIRED, REJECTED, WITHDRAWN }
    public enum Decision { APPROVED, REJECTED }
    public enum Moderation { PUBLISH, REJECT, REMOVE }
    public record EmployerInput(@NotBlank @Size(max=150) String name,@NotNull UUID cityId,@NotBlank @Size(max=100) String area,
        @NotBlank @Pattern(regexp="[6-9][0-9]{9}") String phone,@NotBlank @Size(max=1000) String description){}
    public record SeekerInput(@NotBlank @Size(max=100) String name,@NotNull UUID cityId,@NotBlank @Pattern(regexp="[6-9][0-9]{9}") String phone,
        @NotBlank @Size(max=500) String skills,@NotBlank @Size(max=250) String education,@NotNull @Min(0) @Max(60) Integer experienceYears,
        @Size(max=1500) String summary,@NotNull Boolean alertsEnabled,@Size(max=80) String alertCategory){}
    public record JobInput(@NotBlank @Size(max=150) String title,@NotBlank @Size(max=80) String category,@NotBlank @Size(max=100) String area,
        @NotBlank @Size(max=2000) String description,@NotBlank @Size(max=1500) String requirements,@NotNull Type employmentType,
        @NotNull @Min(1) @Max(100) Integer vacancies,@DecimalMin("0") @Digits(integer=10,fraction=2) BigDecimal salaryMin,
        @DecimalMin("0") @Digits(integer=10,fraction=2) BigDecimal salaryMax,@NotNull LocalDate applyBy){}
    public record Verify(@NotNull Decision decision,@Size(max=500) String note){}
    public record Moderate(@NotNull Moderation decision,@Size(max=500) String note){}
    public record Apply(@Size(max=1000) String coverNote,@NotNull @AssertTrue Boolean consent){}
    public record Transition(@NotNull ApplicationStatus status){}
    @GetMapping("/jobs") List<EmploymentService.PublicJob> discover(@RequestParam(defaultValue="") String q,@RequestParam(required=false)UUID cityId,
        @RequestParam(defaultValue="")String category,@RequestParam(required=false)Type employmentType,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return jobs.discover(q,cityId,category,employmentType,page,size);}
    @GetMapping("/jobs/{id}") EmploymentService.PublicJob detail(@PathVariable UUID id){return jobs.publicJob(id);}
    @GetMapping("/job-seeker/me") EmploymentService.Seeker seeker(@AuthenticationPrincipal AuthService.User u){return jobs.seeker(u.id());}
    @PutMapping("/job-seeker/me") EmploymentService.Seeker saveSeeker(@AuthenticationPrincipal AuthService.User u,@Valid @RequestBody SeekerInput b){return jobs.saveSeeker(u.id(),b);}
    @GetMapping("/employer/me") EmploymentService.Employer employer(@AuthenticationPrincipal AuthService.User u){return jobs.employer(u.id());}
    @PutMapping("/employer/me") EmploymentService.Employer submit(@AuthenticationPrincipal AuthService.User u,@Valid @RequestBody EmployerInput b){return jobs.submitEmployer(u.id(),b);}
    @GetMapping("/employer/jobs") List<EmploymentService.ManagedJob> own(@AuthenticationPrincipal AuthService.User u,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return jobs.ownJobs(u.id(),page,size);}
    @PostMapping("/employer/jobs") @ResponseStatus(HttpStatus.CREATED) EmploymentService.ManagedJob create(@AuthenticationPrincipal AuthService.User u,@Valid @RequestBody JobInput b){return jobs.saveJob(u.id(),null,b);}
    @PutMapping("/employer/jobs/{id}") EmploymentService.ManagedJob edit(@AuthenticationPrincipal AuthService.User u,@PathVariable UUID id,@Valid @RequestBody JobInput b){return jobs.saveJob(u.id(),id,b);}
    @PostMapping("/employer/jobs/{id}/submit") EmploymentService.ManagedJob review(@AuthenticationPrincipal AuthService.User u,@PathVariable UUID id){return jobs.submitJob(u.id(),id);}
    @PostMapping("/employer/jobs/{id}/close") EmploymentService.ManagedJob close(@AuthenticationPrincipal AuthService.User u,@PathVariable UUID id){return jobs.closeJob(u.id(),id);}
    @PostMapping("/jobs/{id}/applications") @ResponseStatus(HttpStatus.CREATED) EmploymentService.Application apply(@AuthenticationPrincipal AuthService.User u,@PathVariable UUID id,@Valid @RequestBody Apply b){return jobs.apply(u.id(),id,b);}
    @GetMapping("/job-applications") List<EmploymentService.Application> mine(@AuthenticationPrincipal AuthService.User u,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return jobs.myApplications(u.id(),page,size);}
    @GetMapping("/employer/jobs/{id}/applications") List<EmploymentService.Application> candidates(@AuthenticationPrincipal AuthService.User u,@PathVariable UUID id,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return jobs.candidates(u.id(),id,page,size);}
    @GetMapping("/job-applications/{id}") EmploymentService.Application application(@AuthenticationPrincipal AuthService.User u,@PathVariable UUID id){return jobs.application(u.id(),id);}
    @PostMapping("/job-applications/{id}/status") EmploymentService.Application transition(@AuthenticationPrincipal AuthService.User u,@PathVariable UUID id,@Valid @RequestBody Transition b){return jobs.transition(u.id(),id,b.status());}
    @GetMapping("/admin/employers") List<EmploymentService.Employer> employers(@RequestParam(defaultValue="")String status,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return jobs.employers(status,page,size);}
    @PostMapping("/admin/employers/{id}/verification") EmploymentService.Employer verify(@AuthenticationPrincipal AuthService.User u,@PathVariable UUID id,@Valid @RequestBody Verify b){return jobs.verify(u.id(),id,b);}
    @GetMapping("/admin/jobs") List<EmploymentService.ManagedJob> queue(@RequestParam(required=false) JobStatus status,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size){return jobs.queue(status,page,size);}
    @PostMapping("/admin/jobs/{id}/moderation") EmploymentService.ManagedJob moderate(@AuthenticationPrincipal AuthService.User u,@PathVariable UUID id,@Valid @RequestBody Moderate b){return jobs.moderate(u.id(),id,b);}
    @GetMapping("/admin/employment/summary") EmploymentService.Summary summary(){return jobs.summary();}
}
