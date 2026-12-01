package user1.performance.attendance;

import hr.common.Session;
import hr.db.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

/**
 * 근태(attendance) / 근무표(work_schedules) DAO.
 * 사용 화면: USR-03 출퇴근(ClockPanel), USR-04 내 근태
 *
 * employee_id 는 화면에서 받지 않고 항상 Session.employeeId 로 결정한다.
 * → 일반 사용자는 DAO 수준에서도 본인 기록만 조회/기록 가능.
 */
public class AttendanceDAO {

    // attendance.status 코드
    public static final String SCHEDULED = "SCHEDULED";
    public static final String NORMAL = "NORMAL";
    public static final String LATE = "LATE";
    public static final String EARLY_LEAVE = "EARLY_LEAVE";
    public static final String ABSENT = "ABSENT";
    public static final String LEAVE = "LEAVE";

    // ------------------------------------------------------------------ DTO

    public static class Schedule {
        public int scheduleId;
        public String scheduleName;
        public LocalTime startTime;
        public LocalTime endTime;
        public int breakMinutes;

        /** 예: 주간 (09:00 ~ 18:00) */
        @Override
        public String toString() {
            return scheduleName + " (" + startTime + " ~ " + endTime + ")";
        }
    }

    public static class AttendanceRecord {
        public int attendanceId;
        public int employeeId;
        public Integer scheduleId;
        public String scheduleName;
        public LocalTime scheduleStart;
        public LocalTime scheduleEnd;
        public LocalDate workDate;
        public LocalDateTime clockIn;
        public LocalDateTime clockOut;
        public Integer breakMinutes;
        public Integer workMinutes;
        public Integer overtimeMinutes;
        public Integer nightMinutes;
        public String status;
    }

    // ------------------------------------------------------------------ 근무표

    /**
     * 오늘 적용 근무표.
     * work_schedules WHERE is_active AND 오늘 BETWEEN effective_from AND IFNULL(effective_to,'9999-12-31')
     * 여러 개면 가장 최근에 적용 시작된 것.
     *
     * ※ 명세서의 CURDATE() 대신 Java 의 LocalDate.now() 를 ? 로 넘긴다.
     *   Aiven MySQL 서버 시간대는 기본 UTC 라서, 한국 시간 00:00~09:00 사이에는
     *   CURDATE() 가 하루 전 날짜가 되기 때문이다.
     */
    public Schedule findTodaySchedule() throws SQLException {
        String sql = """
                SELECT schedule_id, schedule_name, start_time, end_time, break_minutes
                  FROM work_schedules
                 WHERE is_active = TRUE
                   AND ? BETWEEN effective_from AND IFNULL(effective_to, '9999-12-31')
                 ORDER BY effective_from DESC, schedule_id
                 LIMIT 1
                """;
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setObject(1, LocalDate.now());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapSchedule(rs) : null;
            }
        }
    }

    private Schedule findSchedule(Connection con, int scheduleId) throws SQLException {
        String sql = "SELECT schedule_id, schedule_name, start_time, end_time, break_minutes "
                + "FROM work_schedules WHERE schedule_id = ?";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, scheduleId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapSchedule(rs) : null;
            }
        }
    }

    // ------------------------------------------------------------------ USR-03 출퇴근

    /** 오늘 본인 기록: attendance WHERE employee_id = Session.employeeId AND work_date = 오늘 */
    public AttendanceRecord findMyToday() throws SQLException {
        int empId = requireEmployee();
        String sql = baseSelect() + " WHERE a.employee_id = ? AND a.work_date = ?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, empId);
            ps.setObject(2, LocalDate.now());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRecord(rs) : null;
            }
        }
    }

    /**
     * 출근: clock_in = NOW(), schedule_id, break_minutes(근무표 기본 휴게 복사), status = NORMAL/LATE.
     * 관리자가 미리 만든 SCHEDULED 행이 있으면 UPDATE, 없으면 INSERT.
     * UNIQUE(employee_id, work_date) 로 하루 2번 출근 방지.
     */
    public void clockIn() throws SQLException {
        int empId = requireEmployee();
        try (Connection con = DBConnection.getConnection()) {
            requireActiveEmployee(con, empId);

            Schedule sch = findTodaySchedule();
            if (sch == null) {
                throw new IllegalStateException("오늘 적용되는 근무표가 없습니다. 관리자에게 문의하세요.");
            }
            LocalDateTime now = LocalDateTime.now().withNano(0);
            LocalDate today = now.toLocalDate();
            String status = AttendanceCalculator.clockInStatus(today, now, sch.startTime);

            AttendanceRecord today0 = findMyToday();
            if (today0 != null) {
                if (LEAVE.equals(today0.status)) {
                    throw new IllegalStateException("오늘은 휴가일입니다.");
                }
                if (today0.clockIn != null || !SCHEDULED.equals(today0.status)) {
                    throw new IllegalStateException("오늘은 이미 출근 기록이 있습니다.");
                }
                // 관리자가 미리 만든 SCHEDULED 행 → UPDATE
                String upd = """
                        UPDATE attendance
                           SET clock_in = ?, schedule_id = ?, break_minutes = ?, status = ?
                         WHERE attendance_id = ? AND employee_id = ? AND status = 'SCHEDULED'
                        """;
                try (PreparedStatement ps = con.prepareStatement(upd)) {
                    ps.setTimestamp(1, Timestamp.valueOf(now));
                    ps.setInt(2, sch.scheduleId);
                    ps.setInt(3, sch.breakMinutes);
                    ps.setString(4, status);
                    ps.setInt(5, today0.attendanceId);
                    ps.setInt(6, empId);
                    if (ps.executeUpdate() == 0) {
                        throw new IllegalStateException("출근 처리 중 기록이 변경되었습니다. 다시 시도하세요.");
                    }
                }
                return;
            }

            String ins = """
                    INSERT INTO attendance (employee_id, schedule_id, work_date, clock_in, break_minutes, status)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """;
            try (PreparedStatement ps = con.prepareStatement(ins)) {
                ps.setInt(1, empId);
                ps.setInt(2, sch.scheduleId);
                ps.setObject(3, today);
                ps.setTimestamp(4, Timestamp.valueOf(now));
                ps.setInt(5, sch.breakMinutes);
                ps.setString(6, status);
                ps.executeUpdate();
            } catch (SQLIntegrityConstraintViolationException dup) {
                // 동시에 두 번 눌린 경우 UNIQUE(employee_id, work_date) 가 막아 준다
                throw new IllegalStateException("오늘은 이미 출근 기록이 있습니다.");
            }
        }
    }

    /**
     * 퇴근: AttendanceCalculator 로 근무·연장·야간 분 계산 → clock_out, minutes, status UPDATE.
     * 오늘 기록이 없으면 어제 출근 후 퇴근하지 않은 기록(야간 근무)을 찾는다.
     */
    public void clockOut() throws SQLException {
        int empId = requireEmployee();
        LocalDateTime now = LocalDateTime.now().withNano(0);

        try (Connection con = DBConnection.getConnection()) {
            AttendanceRecord open = null;
            String sql = baseSelect()
                    + " WHERE a.employee_id = ? AND a.clock_in IS NOT NULL AND a.clock_out IS NULL"
                    + "   AND a.work_date >= ?"
                    + " ORDER BY a.work_date DESC LIMIT 1";
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setInt(1, empId);
                ps.setObject(2, now.toLocalDate().minusDays(1));
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) open = mapRecord(rs);
                }
            }
            if (open == null) {
                throw new IllegalStateException("퇴근할 출근 기록이 없습니다.");
            }
            Schedule sch = findSchedule(con, open.scheduleId);
            int brk = open.breakMinutes == null ? sch.breakMinutes : open.breakMinutes;

            AttendanceCalculator.Result r = AttendanceCalculator.calculate(
                    open.workDate, open.clockIn, now, brk, sch.startTime, sch.endTime, open.status);

            String upd = """
                    UPDATE attendance
                       SET clock_out = ?, work_minutes = ?, overtime_minutes = ?, night_minutes = ?, status = ?
                     WHERE attendance_id = ? AND employee_id = ? AND clock_out IS NULL
                    """;
            try (PreparedStatement ps = con.prepareStatement(upd)) {
                ps.setTimestamp(1, Timestamp.valueOf(now));
                ps.setInt(2, r.workMinutes);
                ps.setInt(3, r.overtimeMinutes);
                ps.setInt(4, r.nightMinutes);
                ps.setString(5, r.status);
                ps.setInt(6, open.attendanceId);
                ps.setInt(7, empId);
                if (ps.executeUpdate() == 0) {
                    throw new IllegalStateException("이미 퇴근 처리된 기록입니다.");
                }
            }
        }
    }

    /** 이번 주(월~일) 본인 기록 */
    public List<AttendanceRecord> findMyWeek(LocalDate anyDayOfWeek) throws SQLException {
        LocalDate mon = anyDayOfWeek.with(DayOfWeek.MONDAY);
        return findMyRange(mon, mon.plusDays(6));
    }

    /** 이번 달 본인 근무시간 합계(분) - JProgressBar 용 */
    public int sumMyWorkMinutes(YearMonth ym) throws SQLException {
        int empId = requireEmployee();
        String sql = "SELECT IFNULL(SUM(work_minutes), 0) FROM attendance "
                + "WHERE employee_id = ? AND work_date BETWEEN ? AND ?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, empId);
            ps.setObject(2, ym.atDay(1));
            ps.setObject(3, ym.atEndOfMonth());
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    // ------------------------------------------------------------------ USR-04 내 근태

    /** 본인 월별 기록 */
    public List<AttendanceRecord> findMyMonthly(YearMonth ym) throws SQLException {
        return findMyRange(ym.atDay(1), ym.atEndOfMonth());
    }

    public List<AttendanceRecord> findMyRange(LocalDate from, LocalDate to) throws SQLException {
        int empId = requireEmployee();
        String sql = baseSelect()
                + " WHERE a.employee_id = ? AND a.work_date BETWEEN ? AND ? ORDER BY a.work_date";
        List<AttendanceRecord> list = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, empId);
            ps.setObject(2, from);
            ps.setObject(3, to);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRecord(rs));
            }
        }
        return list;
    }

    // ------------------------------------------------------------------ 표시용 유틸

    public static String statusLabel(String code) {
        if (code == null) return "";
        return switch (code) {
            case SCHEDULED -> "예정";
            case NORMAL -> "정상";
            case LATE -> "지각";
            case EARLY_LEAVE -> "조퇴";
            case ABSENT -> "결근";
            case LEAVE -> "휴가";
            default -> code;
        };
    }

    /** 분 → "08:00" (표 표시용), 0 또는 null 이면 "-" */
    public static String hhmm(Integer minutes) {
        if (minutes == null || minutes <= 0) return "-";
        return String.format("%02d:%02d", minutes / 60, minutes % 60);
    }

    /** 분 → "8시간 00분" */
    public static String hoursText(int minutes) {
        return String.format("%d시간 %02d분", minutes / 60, minutes % 60);
    }

    // ------------------------------------------------------------------ 내부

    private int requireEmployee() {
        if (!(Session.role != null)) {
            throw new SecurityException("로그인이 필요합니다.");
        }
        return Session.employeeId;
    }

    /** employees.status = 'ACTIVE' (재직자)만 출퇴근 가능 */
    private void requireActiveEmployee(Connection con, int empId) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(
                "SELECT status FROM employees WHERE employee_id = ?")) {
            ps.setInt(1, empId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next() || !"ACTIVE".equals(rs.getString(1))) {
                    throw new SecurityException("재직 중인 직원만 출퇴근을 기록할 수 있습니다.");
                }
            }
        }
    }

    private String baseSelect() {
        return """
                SELECT a.attendance_id, a.employee_id, a.schedule_id, w.schedule_name,
                       w.start_time, w.end_time, a.work_date, a.clock_in, a.clock_out,
                       a.break_minutes, a.work_minutes, a.overtime_minutes, a.night_minutes, a.status
                  FROM attendance a
                  LEFT JOIN work_schedules w ON w.schedule_id = a.schedule_id
                """;
    }

    private Schedule mapSchedule(ResultSet rs) throws SQLException {
        Schedule s = new Schedule();
        s.scheduleId = rs.getInt("schedule_id");
        s.scheduleName = rs.getString("schedule_name");
        s.startTime = rs.getTime("start_time").toLocalTime();
        s.endTime = rs.getTime("end_time").toLocalTime();
        s.breakMinutes = rs.getInt("break_minutes");
        return s;
    }

    private AttendanceRecord mapRecord(ResultSet rs) throws SQLException {
        AttendanceRecord r = new AttendanceRecord();
        r.attendanceId = rs.getInt("attendance_id");
        r.employeeId = rs.getInt("employee_id");
        r.scheduleId = (Integer) rs.getObject("schedule_id");
        r.scheduleName = rs.getString("schedule_name");
        java.sql.Time st = rs.getTime("start_time"), et = rs.getTime("end_time");
        r.scheduleStart = st == null ? null : st.toLocalTime();
        r.scheduleEnd = et == null ? null : et.toLocalTime();
        r.workDate = rs.getDate("work_date").toLocalDate();
        Timestamp in = rs.getTimestamp("clock_in"), out = rs.getTimestamp("clock_out");
        r.clockIn = in == null ? null : in.toLocalDateTime();
        r.clockOut = out == null ? null : out.toLocalDateTime();
        r.breakMinutes = intOrNull(rs, "break_minutes");
        r.workMinutes = intOrNull(rs, "work_minutes");
        r.overtimeMinutes = intOrNull(rs, "overtime_minutes");
        r.nightMinutes = intOrNull(rs, "night_minutes");
        r.status = rs.getString("status");
        return r;
    }

    private static Integer intOrNull(ResultSet rs, String col) throws SQLException {
        int v = rs.getInt(col);
        return rs.wasNull() ? null : v;
    }
}
