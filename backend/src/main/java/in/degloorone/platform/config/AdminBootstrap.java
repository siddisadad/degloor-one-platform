package in.degloorone.platform.config;
import in.degloorone.platform.auth.AuthService;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.core.annotation.Order;
@Configuration
public class AdminBootstrap {
    @Bean @Order(1) ApplicationRunner bootstrap(AuthService auth, JdbcTemplate db,TransactionTemplate transaction,@Value("${app.admin-email}") String email,@Value("${app.admin-password}") String password,@Value("${app.admin-role}") String role,@Value("${app.provisioning-only:false}") boolean provisioning){return args->transaction.executeWithoutResult(status->{
        if(!java.util.Set.of("ADMIN","SUPER_ADMIN").contains(role))throw new IllegalStateException("APP_ADMIN_ROLE must be ADMIN or SUPER_ADMIN");
        if(email.isBlank() && password.isBlank())return;
        if(email.isBlank() || password.isBlank())throw new IllegalStateException("Both bootstrap admin variables must be set");
        String lockName="degloorone-admin-bootstrap";
        Integer acquired=db.queryForObject("SELECT GET_LOCK(?,10)",Integer.class,lockName);
        if(!Integer.valueOf(1).equals(acquired))throw new IllegalStateException("Unable to acquire the administrator bootstrap lock");
        try {
            String normalized=email.strip().toLowerCase(Locale.ROOT);
            var existing=db.queryForList("SELECT id FROM users WHERE email=?",String.class,normalized);
            if(!existing.isEmpty()){
                var roles=db.queryForList("SELECT role_name FROM user_roles WHERE user_id=?",String.class,existing.getFirst());
                if(provisioning&&!roles.contains("SUPER_ADMIN"))throw new IllegalStateException("Initial provisioning cannot elevate or replace an existing administrator");
                if(!roles.contains("ADMIN")&&!roles.contains("SUPER_ADMIN"))throw new IllegalStateException("Bootstrap will not elevate an existing non-admin account");return;
            }
            if(provisioning&&Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM user_roles WHERE role_name='SUPER_ADMIN')",Boolean.class)))throw new IllegalStateException("A super administrator already exists; use the approved recovery process");
            var user=auth.register(normalized,"Platform Administrator",password);
            db.update("INSERT INTO user_roles(user_id,role_name) VALUES (?, ?)",user.id().toString(),role);
        } finally {
            db.queryForObject("SELECT RELEASE_LOCK(?)",Integer.class,lockName);
        }
    });}
}
