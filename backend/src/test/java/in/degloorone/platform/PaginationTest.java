package in.degloorone.platform;
import in.degloorone.platform.business.BusinessService;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
class PaginationTest {
 @Test void validatesPagination(){assertEquals(40,BusinessService.offset(2,20));assertThrows(ResponseStatusException.class,()->BusinessService.offset(-1,20));assertThrows(ResponseStatusException.class,()->BusinessService.offset(0,101));}
}
