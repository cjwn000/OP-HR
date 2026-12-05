package hr.attendance;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * 근무/연장/야간(분) 계산과 지각·조퇴 판정.
 * ADM-11 재계산과 USR-03 출퇴근에서 같이 쓴다(변경 시 장지원·변재정 협의).
 */
public final class AttendanceCalculator {

    public record Result(int workMinutes, int overtimeMinutes, int nightMinutes, String status) {
    }

    private AttendanceCalculator() {
    }

    /**
     * @param workDate      근무일(출근일 기준)
     * @param breakMinutes  이 기록의 휴게(분)
     * @param start         근무표 시작, end 근무표 종료 (종료 ≤ 시작이면 익일 종료 = 야간 근무표)
     * @param scheduleBreak 근무표 기본 휴게(분)
     */
    public static Result calculate(LocalDate workDate, LocalDateTime in, LocalDateTime out, int breakMinutes,
                                   LocalTime start, LocalTime end, int scheduleBreak) {
        LocalDateTime scheduleStart = workDate.atTime(start);
        LocalDateTime scheduleEnd = workDate.atTime(end);
        if (!end.isAfter(start)) scheduleEnd = scheduleEnd.plusDays(1);

        int scheduled = minutes(scheduleStart, scheduleEnd) - scheduleBreak;
        int work = Math.max(0, minutes(in, out) - breakMinutes);
        int overtime = Math.max(0, work - scheduled);

        // 22:00~다음날 06:00 구간과 겹치는 분 (전날 밤 구간부터 확인)
        int night = 0;
        for (LocalDate d = in.toLocalDate().minusDays(1); !d.isAfter(out.toLocalDate()); d = d.plusDays(1))
            night += overlap(in, out, d.atTime(22, 0), d.plusDays(1).atTime(6, 0));

        String status = in.isAfter(scheduleStart) ? "LATE"
                : out.isBefore(scheduleEnd) ? "EARLY_LEAVE" : "NORMAL";

        return new Result(work, overtime, night, status);
    }

    /** 출근만 했을 때(퇴근 전) 상태 */
    public static String clockInStatus(LocalDate workDate, LocalDateTime in, LocalTime start) {
        return in.isAfter(workDate.atTime(start)) ? "LATE" : "NORMAL";
    }

    private static int minutes(LocalDateTime from, LocalDateTime to) {
        return (int) Duration.between(from, to).toMinutes();
    }

    private static int overlap(LocalDateTime a1, LocalDateTime a2, LocalDateTime b1, LocalDateTime b2) {
        LocalDateTime s = a1.isAfter(b1) ? a1 : b1;
        LocalDateTime e = a2.isBefore(b2) ? a2 : b2;
        return s.isBefore(e) ? minutes(s, e) : 0;
    }
}
