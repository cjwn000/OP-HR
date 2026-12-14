package hr.attendance;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AttendanceCalculatorTest {

    private static final LocalDate DAY = LocalDate.of(2026, 11, 10);

    private AttendanceCalculator.Result day(String in, String out) {
        return AttendanceCalculator.calculate(DAY,
                LocalDateTime.parse(in), LocalDateTime.parse(out), 60,
                LocalTime.of(9, 0), LocalTime.of(18, 0), 60);
    }

    @Test
    void normalDayWithOvertime() {
        assertEquals(new AttendanceCalculator.Result(632, 152, 0, "NORMAL"),
                day("2026-11-10T08:58", "2026-11-10T20:30"));
    }

    @Test
    void lateAndEarlyLeave() {
        assertEquals("LATE", day("2026-11-10T09:07", "2026-11-10T18:02").status());

        AttendanceCalculator.Result early = day("2026-11-10T08:55", "2026-11-10T17:00");
        assertEquals("EARLY_LEAVE", early.status());
        assertEquals(425, early.workMinutes());
    }

    @Test
    void nightShiftEndsNextDay() {
        AttendanceCalculator.Result r = AttendanceCalculator.calculate(DAY,
                LocalDateTime.parse("2026-11-10T21:58"), LocalDateTime.parse("2026-11-11T07:02"), 60,
                LocalTime.of(22, 0), LocalTime.of(7, 0), 60);

        assertEquals(new AttendanceCalculator.Result(484, 4, 480, "NORMAL"), r);
    }

    @Test
    void lateNightOvertimeCountsNightMinutes() {
        assertEquals(30, day("2026-11-10T09:00", "2026-11-10T22:30").nightMinutes());
    }
}
