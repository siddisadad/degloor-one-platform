package in.degloorone.platform.growth;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static in.degloorone.platform.growth.GrowthController.DiscountType.*;
class GrowthTest {
    @Test void discountRoundsHalfUpAndPreservesPositiveBasket(){
        assertEquals(new BigDecimal("10.03"),GrowthService.discount(PERCENT,new BigDecimal("10"),new BigDecimal("100.25")));
        assertEquals(new BigDecimal("20.00"),GrowthService.discount(FIXED,new BigDecimal("20"),new BigDecimal("100.25")));
        assertEquals(new BigDecimal("0.00"),GrowthService.discount(PERCENT,new BigDecimal("90"),new BigDecimal("0.01")));
        assertEquals(new BigDecimal("0.00"),GrowthService.discount(PERCENT,new BigDecimal("90"),BigDecimal.ZERO));
    }
    @Test void reportRangeIsBounded(){
        LocalDate today=LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"));
        assertEquals(today.minusDays(29),SalesAnalytics.range(null,null).from());
        assertEquals(today.minusDays(89),SalesAnalytics.range(today.minusDays(89),today).from());
        assertThrows(ResponseStatusException.class,()->SalesAnalytics.range(today.minusDays(90),today));
        assertThrows(ResponseStatusException.class,()->SalesAnalytics.range(today,today.plusDays(1)));
    }
    @Test void csvEscapesFormulaLikeAndQuotedText(){
        assertEquals("\"'=SUM(1,2)\"",SalesAnalytics.csvCell("=SUM(1,2)"));
        assertEquals("\"'  +1\"",SalesAnalytics.csvCell("  +1"));
        assertEquals("\"Two \"\"quoted\"\" words\"",SalesAnalytics.csvCell("Two \"quoted\" words"));
    }
}
