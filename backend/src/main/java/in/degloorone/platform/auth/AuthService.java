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
        try{db.update("INSERT INTO users(id,email,display_name,password_hash) VALUES (?,?,?,?)",id,email(email),name.strip(),encoder.encode(password));}
        catch(DuplicateKeyException e){throw new ResponseStatusException(HttpStatus.CONFLICT,"Account could not be registered");}
        db.update("INSERT INTO user_roles(user_id,role_name) VALUES (?, 'CUSTOMER')",id); return user(id);
    }
    @Transactional public TokenPair login(String email,String password){
        var rows=db.query("SELECT id,password_hash FROM users WHERE email=? AND active",(r,n)->new LoginRow(r.getObject(1,UUID.class),r.getString(2)),email(email));
        String hash=rows.isEmpty()?dummyHash:rows.getFirst().hash();
        if(password.getBytes(StandardCharsets.UTF_8).length>72 || !encoder.matches(password,hash) || rows.isEmpty())throw denied();
        UUID id=rows.getFirst().id();
        lockActive(id);
        return issue(id);
    }
    @Transactional public TokenPair refresh(String refresh){
        String hash=Tokens.hash(refresh);
        var candidates=db.query("SELECT user_id FROM sessions WHERE refresh_hash=? AND refresh_expires_at>now()",(r,n)->r.getObject(1,UUID.class),hash);
        if(candidates.isEmpty())throw denied();
        lockActive(candidates.getFirst());
        var rows=db.query("SELECT id,user_id FROM sessions WHERE refresh_hash=? AND refresh_expires_at>now() FOR UPDATE",(r,n)->new Session(r.getObject(1,UUID.class),r.getObject(2,UUID.class)),hash);
        if(rows.isEmpty())throw denied(); var session=rows.getFirst(); db.update("DELETE FROM sessions WHERE id=?",session.id()); return issue(session.userId());
    }
    @Transactional public void logout(String access){db.update("DELETE FROM sessions WHERE access_hash=?",Tokens.hash(access));}
    private void lockActive(UUID id){
        if(db.query("SELECT id FROM users WHERE id=? AND active FOR UPDATE",(r,n)->r.getObject(1,UUID.class),id).isEmpty())throw denied();
    }
    private TokenPair issue(UUID userId){String access=Tokens.generate(),refresh=Tokens.generate();db.update("INSERT INTO sessions(id,user_id,access_hash,refresh_hash,access_expires_at,refresh_expires_at) VALUES (?,?,?,?,?,?)",UUID.randomUUID(),userId,Tokens.hash(access),Tokens.hash(refresh),OffsetDateTime.now().plusMinutes(15),OffsetDateTime.now().plusDays(7));return new TokenPair(access,refresh,900,user(userId));}
    public Optional<User> authenticate(String access){return db.query("SELECT u.id,u.email,u.display_name,ARRAY(SELECT role_name FROM user_roles WHERE user_id=u.id ORDER BY role_name) roles FROM sessions s JOIN users u ON u.id=s.user_id WHERE access_hash=? AND access_expires_at>now() AND u.active",(r,n)->new User(r.getObject(1,UUID.class),r.getString(2),r.getString(3),Arrays.asList((String[])r.getArray(4).getArray())),Tokens.hash(access)).stream().findFirst();}
    public User user(UUID id){var roles=db.queryForList("SELECT role_name FROM user_roles WHERE user_id=? ORDER BY role_name",String.class,id);return db.queryForObject("SELECT id,email,display_name FROM users WHERE id=? AND active",(r,n)->new User(r.getObject(1,UUID.class),r.getString(2),r.getString(3),roles),id);}
    private ResponseStatusException denied(){return new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Invalid or expired credentials");}
}
