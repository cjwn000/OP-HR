package hr.payroll;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.YearMonth;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PayrollCalculatorTest {

    private static final BigDecimal BASE = new BigDecimal("3300000");
    private static final BigDecimal HOURLY = BASE.divide(BigDecimal.valueOf(209), 4, java.math.RoundingMode.DOWN);

    private long amount(String type, String multiplier, String defaultAmount, String override, long ot, long night) {
        return PayrollCalculator.amount(type, BASE, HOURLY,
                multiplier == null ? null : new BigDecimal(multiplier),
                defaultAmount == null ? null : new BigDecimal(defaultAmount),
                override == null ? null : new BigDecimal(override), ot, night).longValueExact();
    }

    @Test
    void fixedAndPercent() {
        assertEquals(200000, amount("FIXED", null, "200000", null, 0, 0));
        assertEquals(330000, amount("PERCENT", "0.1", null, null, 0, 0));
        assertEquals(148500, amount("DEDUCT_PERCENT", "0.045", null, null, 0, 0));
    }

    @Test
    void overrideWins() {
        assertEquals(300000, amount("PERCENT", "0.1", null, "300000", 0, 0));
    }

    @Test
    void overtimeAndNightUseOrdinaryHourlyWage() {
        // 통상시급 15789.4736 × 1.5 × 120분/60 = 47368.42 → 47368 (원 미만 절사)
        assertEquals(47368, amount("OVERTIME_RATE", "1.5", null, null, 120, 0));
        assertEquals(7894, amount("NIGHT_RATE", "0.5", null, null, 0, 60));
    }

    @Test
    void weekdaysInMonth() {
        assertEquals(21, PayrollCalculator.weekdays(YearMonth.of(2026, 11)));
        assertEquals(20, PayrollCalculator.weekdays(YearMonth.of(2026, 2)));
    }
}
