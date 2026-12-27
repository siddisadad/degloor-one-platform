package in.degloorone.platform.auth;
import java.time.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
@Service
public class AuthService {
    private final JdbcTemplate db; private final PasswordEncoder encoder;
    private final String dummyHash;
    public AuthService(JdbcTemplate db,PasswordEncoder encoder){this.db=db;this.encoder=encoder;this.dummyHash=encoder.encode(Tokens.generate());}
    public record User(UUID id,String email,String displayName,List<String> roles) {}
    public record TokenPair(String accessToken,String refreshToken,long expiresIn,User user) {}
    private record LoginRow(UUID id,String hash){}
    private record Session(UUID id,UUID userId){}
    private String email(String value){return value.strip().toLowerCase(Locale.ROOT);}
    private void passwordCheck(String password){if(password.length()<12 || password.getBytes(StandardCharsets.UTF_8).length>72)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Password must have at least 12 characters and at most 72 UTF-8 bytes");}
    @Transactional public User register(String email,String name,String password){
        passwordCheck(password); UUID id=UUID.randomUUID();
        try{db.update("INSERT INTO users(id,email,display_name,password_hash) VALUES (?,?,?,?)",id.toString(),email(email),name.strip(),encoder.encode(password));}
        catch(DuplicateKeyException e){throw new ResponseStatusException(HttpStatus.CONFLICT,"Account could not be registered");}
        db.update("INSERT INTO user_roles(user_id,role_name) VALUES (?, 'CUSTOMER')",id.toString()); return user(id);
    }
    @Transactional public TokenPair login(String email,String password){
        var rows=db.query("SELECT id,password_hash FROM users WHERE email=? AND active",(r,n)->new LoginRow(UUID.fromString(r.getString(1)),r.getString(2)),email(email));
        String hash=rows.isEmpty()?dummyHash:rows.getFirst().hash();
        if(password.getBytes(StandardCharsets.UTF_8).length>72 || !encoder.matches(password,hash) || rows.isEmpty())throw denied();
        UUID id=rows.getFirst().id();
        lockActive(id);
        return issue(id);
    }
    @Transactional public TokenPair refresh(String refresh){
        String hash=Tokens.hash(refresh);
        var candidates=db.query("SELECT user_id FROM sessions WHERE refresh_hash=? AND refresh_expires_at>UTC_TIMESTAMP(6)",(r,n)->UUID.fromString(r.getString(1)),hash);
        if(candidates.isEmpty())throw denied();
        lockActive(candidates.getFirst());
        var rows=db.query("SELECT id,user_id FROM sessions WHERE refresh_hash=? AND refresh_expires_at>UTC_TIMESTAMP(6) FOR UPDATE",(r,n)->new Session(UUID.fromString(r.getString(1)),UUID.fromString(r.getString(2))),hash);
        if(rows.isEmpty())throw denied(); var session=rows.getFirst(); db.update("DELETE FROM sessions WHERE id=?",session.id().toString()); return issue(session.userId());
    }
    @Transactional public void logout(String access){db.update("DELETE FROM sessions WHERE access_hash=?",Tokens.hash(access));}
    private void lockActive(UUID id){
        if(db.query("SELECT id FROM users WHERE id=? AND active FOR UPDATE",(r,n)->r.getString(1),id.toString()).isEmpty())throw denied();
    }
    private TokenPair issue(UUID userId){String access=Tokens.generate(),refresh=Tokens.generate();db.update("INSERT INTO sessions(id,user_id,access_hash,refresh_hash,access_expires_at,refresh_expires_at) VALUES (?,?,?,?,?,?)",UUID.randomUUID().toString(),userId.toString(),Tokens.hash(access),Tokens.hash(refresh),OffsetDateTime.now().plusMinutes(15),OffsetDateTime.now().plusDays(7));return new TokenPair(access,refresh,900,user(userId));}
    public Optional<User> authenticate(String access){
        var rows=db.query("SELECT u.id,u.email,u.display_name FROM sessions s JOIN users u ON u.id=s.user_id WHERE s.access_hash=? AND s.access_expires_at>UTC_TIMESTAMP(6) AND u.active",
            (r,n)->new User(UUID.fromString(r.getString("id")),r.getString("email"),r.getString("display_name"),List.of()),Tokens.hash(access));
        if(rows.isEmpty())return Optional.empty();
        User user=rows.getFirst();
        return Optional.of(new User(user.id(),user.email(),user.displayName(),roles(user.id())));
    }
    public User user(UUID id){
        var rows=db.query("SELECT id,email,display_name FROM users WHERE id=? AND active",
            (r,n)->new User(UUID.fromString(r.getString("id")),r.getString("email"),r.getString("display_name"),List.of()),id.toString());
        if(rows.isEmpty())throw denied();
        User user=rows.getFirst();
        return new User(user.id(),user.email(),user.displayName(),roles(id));
    }
    private List<String> roles(UUID id){return db.queryForList("SELECT role_name FROM user_roles WHERE user_id=? ORDER BY role_name",String.class,id.toString());}
    private ResponseStatusException denied(){return new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Invalid or expired credentials");}
}
