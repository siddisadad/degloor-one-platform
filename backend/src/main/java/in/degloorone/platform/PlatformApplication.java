package in.degloorone.platform;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class PlatformApplication {
    public static void main(String[] args) {
        var context = SpringApplication.run(PlatformApplication.class, args);
        if (context.getEnvironment().getProperty("app.provisioning-only", Boolean.class, false)) {
            System.exit(SpringApplication.exit(context));
        }
    }
}
