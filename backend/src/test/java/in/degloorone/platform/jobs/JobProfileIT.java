package in.degloorone.platform.jobs;

import in.degloorone.platform.auth.AuthService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc(print = org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint.NONE)
@Transactional
class JobProfileIT {
    @Autowired MockMvc api;
    @Autowired AuthService auth;

    @Test void createEditAndReloadProfile() throws Exception {
        String email = UUID.randomUUID() + "@example.invalid";
        String password = UUID.randomUUID().toString();
        auth.register(email, "Test Candidate", password);
        String bearer = "Bearer " + auth.login(email, password).accessToken();
        String path = "/api/v1/job-seeker/me";
        api.perform(get(path).header("Authorization", bearer)).andExpect(status().isNotFound());
        for (int years : new int[]{0, 2}) {
            String profile = """
                {"cityId":"10000000-0000-4000-8000-000000000001","name":"Test Candidate",
                 "phone":"9999999999","skills":"Sales","education":"Graduate",
                 "experienceYears":%d,"alertsEnabled":true,"alertCategory":"Retail"}
                """.formatted(years);
            api.perform(put(path).header("Authorization", bearer).contentType("application/json").content(profile))
                .andExpect(status().isOk()).andExpect(jsonPath("$.experienceYears").value(years));
        }
        api.perform(get(path).header("Authorization", bearer)).andExpect(status().isOk())
            .andExpect(jsonPath("$.experienceYears").value(2))
            .andExpect(jsonPath("$.cityName").value("Degloor"));
        api.perform(get("/api/v1/users/me").header("Authorization", bearer))
            .andExpect(jsonPath("$.roles", org.hamcrest.Matchers.hasItem("JOB_SEEKER")));
    }
}
