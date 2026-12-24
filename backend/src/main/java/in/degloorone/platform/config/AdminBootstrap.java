package in.degloorone.platform.config;
import in.degloorone.platform.auth.AuthService;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
@Configuration
public class AdminBootstrap {
    @Bean ApplicationRunner bootstrap(AuthService auth, JdbcTemplate db,@Value("${app.admin-email}") String email,@Value("${app.admin-password}") String password){return args->{
        if(email.isBlank() && password.isBlank())return;
        if(email.isBlank() || password.isBlank())throw new IllegalStateException("Both bootstrap admin variables must be set");
        String normalized=email.strip().toLowerCase(Locale.ROOT);
        var existing=db.queryForList("SELECT id FROM users WHERE email=?",java.util.UUID.class,normalized);
        if(!existing.isEmpty()){
            var roles=db.queryForList("SELECT role_name FROM user_roles WHERE user_id=?",String.class,existing.getFirst());
            if(!roles.contains("ADMIN"))throw new IllegalStateException("Bootstrap will not elevate an existing non-admin account");return;
        }
        var user=auth.register(normalized,"Platform Administrator",password);
        db.update("INSERT INTO user_roles(user_id,role_name) VALUES (?, 'ADMIN')",user.id());
    };}
}
