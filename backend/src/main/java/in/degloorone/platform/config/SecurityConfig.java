package in.degloorone.platform.config;
import in.degloorone.platform.auth.AuthService;
import in.degloorone.platform.common.ApiErrors;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.*;
import org.springframework.web.filter.OncePerRequestFilter;
@Configuration
public class SecurityConfig {
    @Bean PasswordEncoder encoder(){return new BCryptPasswordEncoder(12);}
    @Bean SecurityFilterChain chain(HttpSecurity http,AuthService auth,ObjectMapper json,RequestRateLimiter limiter,TrustedClientAddress clientAddress,Environment environment) throws Exception {
        var bearer=new OncePerRequestFilter(){@Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse resp,FilterChain chain)throws ServletException,IOException{
            String path=req.getServletPath();
            if(path.startsWith("/api/")&&!req.getMethod().equals("OPTIONS")){
                String bucket=Set.of("/api/v1/auth/login","/api/v1/auth/register","/api/v1/auth/refresh").contains(path)?path:"api";
                if(!limiter.allow(clientAddress.resolve(req),bucket)){
                    resp.setStatus(429);resp.setHeader("Retry-After",Long.toString(60-Math.floorMod(System.currentTimeMillis()/1000,60)));
                    resp.setHeader("Cache-Control","no-store");resp.setContentType("application/json");
                    json.writeValue(resp.getWriter(),ApiErrors.body("RATE_LIMITED","Too many requests. Try again later."));return;
                }
            }
            String header=req.getHeader("Authorization");
            if(header!=null && header.startsWith("Bearer ") && header.length()==50){auth.authenticate(header.substring(7)).ifPresent(user->{var roles=user.roles().stream().map(r->new SimpleGrantedAuthority("ROLE_"+r)).toList();SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user,null,roles));});}
            chain.doFilter(req,resp);
        }};
        return http.csrf(csrf->csrf.disable()).cors(cors->{}).sessionManagement(s->s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(e->e.authenticationEntryPoint((req,resp,ex)->{resp.setStatus(401);resp.setContentType("application/json");json.writeValue(resp.getWriter(),ApiErrors.body("UNAUTHORIZED","Sign in required"));}).accessDeniedHandler((req,resp,ex)->{resp.setStatus(403);resp.setContentType("application/json");json.writeValue(resp.getWriter(),ApiErrors.body("FORBIDDEN","Permission denied"));}))
            .authorizeHttpRequests(a->{
                a.requestMatchers("/actuator/health","/actuator/health/liveness","/actuator/health/readiness").permitAll();
                if (environment.acceptsProfiles(Profiles.of("production")))
                    a.requestMatchers(ApiAccessRules.DOCUMENTATION).denyAll();
                else a.requestMatchers(ApiAccessRules.DOCUMENTATION).permitAll();
                a.requestMatchers(HttpMethod.POST,ApiAccessRules.PUBLIC_POST).permitAll()
                    .requestMatchers(ApiAccessRules.ADMIN).hasAnyRole("ADMIN","SUPER_ADMIN")
                    .requestMatchers(HttpMethod.GET,ApiAccessRules.PRIVATE_BUSINESSES).authenticated()
                    .requestMatchers(HttpMethod.GET,ApiAccessRules.PUBLIC_GET).permitAll()
                    .anyRequest().authenticated();
            }).addFilterBefore(bearer,UsernamePasswordAuthenticationFilter.class).build();
    }
    @Bean CorsConfigurationSource cors(@Value("${app.cors-origin}") String origin){var c=new CorsConfiguration();c.setAllowedOrigins(List.of(origin));c.setAllowedMethods(List.of("GET","POST","PUT","DELETE","OPTIONS"));c.setAllowedHeaders(List.of("Authorization","Content-Type"));c.setExposedHeaders(List.of("X-Request-ID","Retry-After"));var source=new UrlBasedCorsConfigurationSource();source.registerCorsConfiguration("/api/**",c);return source;}
}
