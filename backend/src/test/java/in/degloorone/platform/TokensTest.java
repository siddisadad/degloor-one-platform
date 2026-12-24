package in.degloorone.platform;
import in.degloorone.platform.auth.Tokens;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class TokensTest {
 @Test void generatesDistinctUrlSafeTokens(){String a=Tokens.generate(),b=Tokens.generate();assertTrue(a.matches("[A-Za-z0-9_-]{43}"));assertNotEquals(a,b);assertEquals(64,Tokens.hash(a).length());assertEquals(Tokens.hash(a),Tokens.hash(a));assertNotEquals(Tokens.hash(a),Tokens.hash(b));}
}
