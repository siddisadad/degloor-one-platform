package in.degloorone.platform.profile;

import in.degloorone.platform.auth.AuthService;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ProfileService {
    private final JdbcTemplate db;
    private final AuthService auth;
    public ProfileService(JdbcTemplate db, AuthService auth) { this.db = db; this.auth = auth; }
    public record Address(UUID id, UUID cityId, String label, String recipientName, String phone,
                          String line1, String line2, String area, String postalCode, boolean isDefault) {}
    private static final RowMapper<Address> ADDRESS = (r, n) -> new Address(
        r.getObject("id", UUID.class), r.getObject("city_id", UUID.class), r.getString("label"),
        r.getString("recipient_name"), r.getString("phone"), r.getString("line1"), r.getString("line2"),
        r.getString("area"), r.getString("postal_code"), r.getBoolean("is_default"));

    @Transactional public AuthService.User updateName(UUID user, ProfileController.ProfileInput input) {
        db.update("UPDATE users SET display_name=?, updated_at=now() WHERE id=? AND active", input.displayName().strip(), user);
        return auth.user(user);
    }
    public List<Address> addresses(UUID user) {
        return db.query("SELECT * FROM addresses WHERE user_id=? ORDER BY is_default DESC, created_at, id", ADDRESS, user);
    }
    @Transactional public Address create(UUID user, ProfileController.AddressInput input) {
        lockUser(user); requireCity(input.cityId());
        boolean first = !Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM addresses WHERE user_id=?)", Boolean.class, user));
        boolean defaultAddress = first || input.isDefault();
        if (defaultAddress) clearDefault(user);
        UUID id = UUID.randomUUID();
        db.update("INSERT INTO addresses(id,user_id,city_id,label,recipient_name,phone,line1,line2,area,postal_code,is_default) VALUES (?,?,?,?,?,?,?,?,?,?,?)",
            id,user,input.cityId(),input.label().strip(),input.recipientName().strip(),input.phone(),input.line1().strip(),optional(input.line2()),input.area().strip(),input.postalCode(),defaultAddress);
        return owned(user,id);
    }
    @Transactional public Address update(UUID user, UUID id, ProfileController.AddressInput input) {
        lockUser(user); Address existing = owned(user,id); requireCity(input.cityId());
        // To remove a default, choose another address. A non-empty address book always keeps a default.
        boolean defaultAddress = existing.isDefault() || input.isDefault();
        if (defaultAddress) clearDefault(user);
        db.update("UPDATE addresses SET city_id=?,label=?,recipient_name=?,phone=?,line1=?,line2=?,area=?,postal_code=?,is_default=?,updated_at=now() WHERE id=? AND user_id=?",
            input.cityId(),input.label().strip(),input.recipientName().strip(),input.phone(),input.line1().strip(),optional(input.line2()),input.area().strip(),input.postalCode(),defaultAddress,id,user);
        return owned(user,id);
    }
    @Transactional public Address setDefault(UUID user, UUID id) {
        lockUser(user); owned(user,id); clearDefault(user);
        db.update("UPDATE addresses SET is_default=true,updated_at=now() WHERE id=? AND user_id=?",id,user);
        return owned(user,id);
    }
    @Transactional public void delete(UUID user, UUID id) {
        lockUser(user); Address existing = owned(user,id);
        db.update("DELETE FROM addresses WHERE id=? AND user_id=?",id,user);
        if (existing.isDefault()) db.update("UPDATE addresses SET is_default=true,updated_at=now() WHERE id=(SELECT id FROM addresses WHERE user_id=? ORDER BY created_at,id LIMIT 1)",user);
    }
    private void lockUser(UUID user) {
        db.queryForObject("SELECT id FROM users WHERE id=? AND active FOR UPDATE",UUID.class,user);
    }
    private void requireCity(UUID id) {
        if (!Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM cities WHERE id=?)", Boolean.class, id)))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Unknown city");
    }
    private Address owned(UUID user, UUID id) {
        return db.query("SELECT * FROM addresses WHERE user_id=? AND id=?", ADDRESS, user, id).stream().findFirst()
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"Address not found"));
    }
    private void clearDefault(UUID user) { db.update("UPDATE addresses SET is_default=false,updated_at=now() WHERE user_id=? AND is_default",user); }
    private static String optional(String value) { return Objects.requireNonNullElse(value, "").strip(); }
}
