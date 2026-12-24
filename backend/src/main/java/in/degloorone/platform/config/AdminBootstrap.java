package in.degloorone.platform.config;
import in.degloorone.platform.auth.AuthService;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
@Configuration
public class AdminBootstrap {
    @Bean ApplicationRunner bootstrap(AuthService auth, JdbcTemplate db,@Value("${app.admin-email}") String email,@Value("${app.admin-password}") String password,@Value("${app.admin-role}") String role){return args->{
        if(!java.util.Set.of("ADMIN","SUPER_ADMIN").contains(role))throw new IllegalStateException("APP_ADMIN_ROLE must be ADMIN or SUPER_ADMIN");
        if(email.isBlank() && password.isBlank())return;
        if(email.isBlank() || password.isBlank())throw new IllegalStateException("Both bootstrap admin variables must be set");
        String normalized=email.strip().toLowerCase(Locale.ROOT);
        var existing=db.queryForList("SELECT id FROM users WHERE email=?",java.util.UUID.class,normalized);
        if(!existing.isEmpty()){
            var roles=db.queryForList("SELECT role_name FROM user_roles WHERE user_id=?",String.class,existing.getFirst());
            if(!roles.contains("ADMIN")&&!roles.contains("SUPER_ADMIN"))throw new IllegalStateException("Bootstrap will not elevate an existing non-admin account");return;
        }
        var user=auth.register(normalized,"Platform Administrator",password);
        db.update("INSERT INTO user_roles(user_id,role_name) VALUES (?, ?)",user.id(),role);
    };}
}
