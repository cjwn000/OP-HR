package user1.performance.attendance;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * 근무·연장·야간 시간 계산 (DB 접근 없음, 순수 계산).
 * 퇴근 시 AttendanceDAO 가 호출해서 결과를 attendance 에 UPDATE 한다.
 *
 * 교육용 단순 산식:
 *  - 근무(분)  = (퇴근 - 출근) - 휴게
 *  - 연장(분)  = 근무 - 근무표 기준 근무(종료-시작-휴게), 0 미만이면 0
 *  - 야간(분)  = 출근~퇴근 중 22:00 ~ 익일 06:00 에 해당하는 분
 *  - 상태      = 근무표 종료 전에 퇴근하면 EARLY_LEAVE, 아니면 출근 시 판정(NORMAL/LATE) 유지
 */
public final class AttendanceCalculator {

    private static final LocalTime NIGHT_START = LocalTime.of(22, 0);
    private static final LocalTime NIGHT_END = LocalTime.of(6, 0);

    private AttendanceCalculator() {
    }

    /** 계산 결과 */
    public static class Result {
        public final int workMinutes;
        public final int overtimeMinutes;
        public final int nightMinutes;
        public final String status;

        Result(int work, int overtime, int night, String status) {
            this.workMinutes = work;
            this.overtimeMinutes = overtime;
            this.nightMinutes = night;
            this.status = status;
        }
    }

    /**
     * @param workDate      근무일
     * @param clockIn       출근일시
     * @param clockOut      퇴근일시
     * @param breakMinutes  휴게(분)
     * @param schStart      근무표 시작
     * @param schEnd        근무표 종료 (시작보다 이르면 익일 종료로 간주)
     * @param inStatus      출근 시 판정된 상태 (NORMAL / LATE)
     */
    public static Result calculate(LocalDate workDate, LocalDateTime clockIn, LocalDateTime clockOut,
                                   int breakMinutes, LocalTime schStart, LocalTime schEnd,
                                   String inStatus) {
        int total = (int) Duration.between(clockIn, clockOut).toMinutes();
        int work = Math.max(0, total - breakMinutes);

        LocalDateTime start = workDate.atTime(schStart);
        LocalDateTime end = scheduledEnd(workDate, schStart, schEnd);
        int scheduled = (int) Duration.between(start, end).toMinutes() - breakMinutes;
        int overtime = Math.max(0, work - Math.max(0, scheduled));

        String status = clockOut.isBefore(end) ? AttendanceDAO.EARLY_LEAVE : inStatus;
        return new Result(work, overtime, nightMinutes(clockIn, clockOut), status);
    }

    /** 출근 시각 기준 지각 여부 → LATE / NORMAL */
    public static String clockInStatus(LocalDate workDate, LocalDateTime clockIn, LocalTime schStart) {
        return clockIn.isAfter(workDate.atTime(schStart)) ? AttendanceDAO.LATE : AttendanceDAO.NORMAL;
    }

    /** 근무표 기준 예상 근무(분) = 종료 - 시작 - 휴게 */
    public static int scheduledWorkMinutes(LocalTime schStart, LocalTime schEnd, int breakMinutes) {
        LocalDate d = LocalDate.of(2000, 1, 1);
        int m = (int) Duration.between(d.atTime(schStart), scheduledEnd(d, schStart, schEnd)).toMinutes();
        return Math.max(0, m - breakMinutes);
    }

    /** 근무표 종료 일시 (야간 근무표는 익일) */
    public static LocalDateTime scheduledEnd(LocalDate workDate, LocalTime schStart, LocalTime schEnd) {
        LocalDateTime end = workDate.atTime(schEnd);
        return end.isAfter(workDate.atTime(schStart)) ? end : end.plusDays(1);
    }

    /** [from, to] 구간 중 22:00~06:00 에 해당하는 분 */
    public static int nightMinutes(LocalDateTime from, LocalDateTime to) {
        int sum = 0;
        LocalDate d = from.toLocalDate().minusDays(1);
        while (!d.isAfter(to.toLocalDate())) {
            LocalDateTime ns = d.atTime(NIGHT_START);
            LocalDateTime ne = d.plusDays(1).atTime(NIGHT_END);
            LocalDateTime s = from.isAfter(ns) ? from : ns;
            LocalDateTime e = to.isBefore(ne) ? to : ne;
            if (e.isAfter(s)) sum += (int) Duration.between(s, e).toMinutes();
            d = d.plusDays(1);
        }
        return sum;
    }
}
