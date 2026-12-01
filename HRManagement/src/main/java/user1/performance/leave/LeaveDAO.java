package user1.performance.leave;

import hr.common.Session;
import hr.db.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 휴가 신청(leave_requests) / 휴가 유형(leave_types) DAO.
 * 사용 화면: USR-05 휴가 신청, USR-06 휴가 내역
 *
 * employee_id 는 항상 Session.employeeId → 본인 신청만 등록·조회·취소 가능.
 * 승인/반려는 관리자 화면(다른 팀원 담당) 소관이라 여기에는 없다.
 */
public class LeaveDAO {

    // leave_requests.status 코드
    public static final String PENDING = "PENDING";
    public static final String APPROVED = "APPROVED";
    public static final String REJECTED = "REJECTED";
    public static final String CANCELLED = "CANCELLED";

    public static final int REASON_MAX = 200;

    // ------------------------------------------------------------------ DTO

    public static class LeaveType {
        public int leaveTypeId;
        public String leaveName;
        public boolean paid;
        public Integer annualLimit;   // NULL = 한도 없음

        @Override
        public String toString() {   // JComboBox 표시용
            return leaveName + (paid ? "" : " (무급)");
        }
    }

    public static class LeaveRequest {
        public int leaveId;
        public int leaveTypeId;
        public String leaveName;
        public LocalDate startDate;
        public LocalDate endDate;
        public int days;
        public String reason;
        public String status;
        public String approverName;
        public LocalDateTime requestedAt;
        public LocalDateTime processedAt;
    }

    /** 유형별 올해 잔여 현황 */
    public static class Balance {
        public LeaveType type;
        public int approvedDays;
        public int pendingDays;

        /** 한도 없으면 null */
        public Integer remaining() {
            return type.annualLimit == null ? null : type.annualLimit - approvedDays - pendingDays;
        }
    }

    // ------------------------------------------------------------------ 휴가 유형

    /** 활성 휴가 유형 (JComboBox 용, DB 기준값 - 코드에 고정하지 않음) */
    public List<LeaveType> findActiveTypes() throws SQLException {
        String sql = "SELECT leave_type_id, leave_name, paid_flag, annual_limit "
                + "FROM leave_types WHERE is_active = TRUE ORDER BY leave_type_id";
        List<LeaveType> list = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) list.add(mapType(rs));
        }
        return list;
    }

    // ------------------------------------------------------------------ USR-05 휴가 신청

    /**
     * 휴가 신청 INSERT (status = PENDING, requested_at = 지금).
     * 검증: 재직자, 기간 순서, 평일 포함 여부, 기존 신청과 기간 겹침, 연간 한도.
     */
    public void insertRequest(int leaveTypeId, LocalDate start, LocalDate end, String reason) throws SQLException {
        int empId = requireEmployee();
        if (start == null || end == null) throw new IllegalArgumentException("기간을 입력하세요.");
        if (end.isBefore(start)) throw new IllegalArgumentException("종료일이 시작일보다 빠릅니다.");
        if (start.isBefore(LocalDate.now())) throw new IllegalArgumentException("지난 날짜는 신청할 수 없습니다.");
        int days = countDays(start, end);
        if (days == 0) throw new IllegalArgumentException("선택한 기간에 평일이 없습니다.");
        reason = reason == null ? "" : reason.trim();
        if (reason.isEmpty()) throw new IllegalArgumentException("사유를 입력하세요.");
        if (reason.length() > REASON_MAX) throw new IllegalArgumentException("사유는 " + REASON_MAX + "자 이내로 입력하세요.");

        try (Connection con = DBConnection.getConnection()) {
            requireActiveEmployee(con, empId);

            LeaveType type = findType(con, leaveTypeId);
            if (type == null) throw new IllegalArgumentException("사용할 수 없는 휴가 유형입니다.");

            // 대기·승인 상태인 기존 신청과 기간이 겹치면 안 됨
            String overlap = """
                    SELECT COUNT(*) FROM leave_requests
                     WHERE employee_id = ? AND status IN ('PENDING', 'APPROVED')
                       AND start_date <= ? AND end_date >= ?
                    """;
            try (PreparedStatement ps = con.prepareStatement(overlap)) {
                ps.setInt(1, empId);
                ps.setObject(2, end);
                ps.setObject(3, start);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    if (rs.getInt(1) > 0) {
                        throw new IllegalStateException("이미 신청한 휴가와 기간이 겹칩니다.");
                    }
                }
            }

            // 연간 한도 (시작일 연도 기준, 대기 + 승인 합계)
            if (type.annualLimit != null) {
                int used = usedDays(con, empId, leaveTypeId, start.getYear(), true);
                if (used + days > type.annualLimit) {
                    throw new IllegalStateException(String.format(
                            "%s 한도를 넘습니다. (연 %d일, 사용·대기 %d일, 신청 %d일)",
                            type.leaveName, type.annualLimit, used, days));
                }
            }

            String sql = """
                    INSERT INTO leave_requests (employee_id, leave_type_id, start_date, end_date, reason, status, requested_at)
                    VALUES (?, ?, ?, ?, ?, 'PENDING', ?)
                    """;
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setInt(1, empId);
                ps.setInt(2, leaveTypeId);
                ps.setObject(3, start);
                ps.setObject(4, end);
                ps.setString(5, reason);
                ps.setTimestamp(6, Timestamp.valueOf(LocalDateTime.now().withNano(0)));
                ps.executeUpdate();
            }
        }
    }

    /** 올해 유형별 사용(승인)·대기 일수 */
    public List<Balance> findMyBalances(int year) throws SQLException {
        int empId = requireEmployee();
        Map<Integer, Balance> map = new LinkedHashMap<>();
        for (LeaveType t : findActiveTypes()) {
            Balance b = new Balance();
            b.type = t;
            map.put(t.leaveTypeId, b);
        }
        String sql = """
                SELECT leave_type_id, start_date, end_date, status FROM leave_requests
                 WHERE employee_id = ? AND status IN ('PENDING', 'APPROVED') AND YEAR(start_date) = ?
                """;
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, empId);
            ps.setInt(2, year);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Balance b = map.get(rs.getInt("leave_type_id"));
                    if (b == null) continue;   // 비활성된 유형
                    int d = countDays(rs.getDate("start_date").toLocalDate(), rs.getDate("end_date").toLocalDate());
                    if (APPROVED.equals(rs.getString("status"))) b.approvedDays += d;
                    else b.pendingDays += d;
                }
            }
        }
        return new ArrayList<>(map.values());
    }

    // ------------------------------------------------------------------ USR-06 휴가 내역

    /**
     * 본인 신청 내역.
     * @param year   시작일 연도 (null = 전체)
     * @param status 상태 코드 (null = 전체)
     */
    public List<LeaveRequest> findMyRequests(Integer year, String status) throws SQLException {
        int empId = requireEmployee();
        StringBuilder sql = new StringBuilder("""
                SELECT r.leave_id, r.leave_type_id, t.leave_name, r.start_date, r.end_date, r.reason,
                       r.status, a.name AS approver_name, r.requested_at, r.processed_at
                  FROM leave_requests r
                  JOIN leave_types t ON t.leave_type_id = r.leave_type_id
                  LEFT JOIN employees a ON a.employee_id = r.approver_id
                 WHERE r.employee_id = ?
                """);
        if (year != null) sql.append(" AND YEAR(r.start_date) = ?");
        if (status != null) sql.append(" AND r.status = ?");
        sql.append(" ORDER BY r.start_date DESC, r.leave_id DESC");

        List<LeaveRequest> list = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql.toString())) {
            int i = 1;
            ps.setInt(i++, empId);
            if (year != null) ps.setInt(i++, year);
            if (status != null) ps.setString(i, status);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    LeaveRequest r = new LeaveRequest();
                    r.leaveId = rs.getInt("leave_id");
                    r.leaveTypeId = rs.getInt("leave_type_id");
                    r.leaveName = rs.getString("leave_name");
                    r.startDate = rs.getDate("start_date").toLocalDate();
                    r.endDate = rs.getDate("end_date").toLocalDate();
                    r.days = countDays(r.startDate, r.endDate);
                    r.reason = rs.getString("reason");
                    r.status = rs.getString("status");
                    r.approverName = rs.getString("approver_name");
                    Timestamp req = rs.getTimestamp("requested_at"), proc = rs.getTimestamp("processed_at");
                    r.requestedAt = req == null ? null : req.toLocalDateTime();
                    r.processedAt = proc == null ? null : proc.toLocalDateTime();
                    list.add(r);
                }
            }
        }
        return list;
    }

    /**
     * 본인의 대기(PENDING) 신청 취소 → status = CANCELLED (이력 보존을 위해 DELETE 하지 않음).
     * 다른 사람 신청이나 이미 처리된 신청이면 0행이 바뀌므로 예외.
     */
    public void cancelMyRequest(int leaveId) throws SQLException {
        int empId = requireEmployee();
        String sql = """
                UPDATE leave_requests SET status = 'CANCELLED', processed_at = ?
                 WHERE leave_id = ? AND employee_id = ? AND status = 'PENDING'
                """;
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setTimestamp(1, Timestamp.valueOf(LocalDateTime.now().withNano(0)));
            ps.setInt(2, leaveId);
            ps.setInt(3, empId);
            if (ps.executeUpdate() == 0) {
                throw new IllegalStateException("대기 중인 본인 신청만 취소할 수 있습니다.");
            }
        }
    }

    // ------------------------------------------------------------------ 공통

    /** 기간 내 평일(월~금) 수 = 사용 일수 */
    public static int countDays(LocalDate start, LocalDate end) {
        if (start == null || end == null || end.isBefore(start)) return 0;
        int n = 0;
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            if (d.getDayOfWeek() != DayOfWeek.SATURDAY && d.getDayOfWeek() != DayOfWeek.SUNDAY) n++;
        }
        return n;
    }

    public static String statusLabel(String code) {
        if (code == null) return "";
        return switch (code) {
            case PENDING -> "대기";
            case APPROVED -> "승인";
            case REJECTED -> "반려";
            case CANCELLED -> "취소";
            default -> code;
        };
    }

    private int usedDays(Connection con, int empId, int typeId, int year, boolean includePending) throws SQLException {
        String sql = "SELECT start_date, end_date FROM leave_requests "
                + "WHERE employee_id = ? AND leave_type_id = ? AND YEAR(start_date) = ? AND status IN "
                + (includePending ? "('PENDING','APPROVED')" : "('APPROVED')");
        int sum = 0;
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, empId);
            ps.setInt(2, typeId);
            ps.setInt(3, year);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    sum += countDays(rs.getDate(1).toLocalDate(), rs.getDate(2).toLocalDate());
                }
            }
        }
        return sum;
    }

    private LeaveType findType(Connection con, int typeId) throws SQLException {
        String sql = "SELECT leave_type_id, leave_name, paid_flag, annual_limit "
                + "FROM leave_types WHERE leave_type_id = ? AND is_active = TRUE";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, typeId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapType(rs) : null;
            }
        }
    }

    private LeaveType mapType(ResultSet rs) throws SQLException {
        LeaveType t = new LeaveType();
        t.leaveTypeId = rs.getInt("leave_type_id");
        t.leaveName = rs.getString("leave_name");
        t.paid = rs.getBoolean("paid_flag");
        int lim = rs.getInt("annual_limit");
        t.annualLimit = rs.wasNull() ? null : lim;
        return t;
    }

    private int requireEmployee() {
        if (!(Session.role != null)) throw new SecurityException("로그인이 필요합니다.");
        return Session.employeeId;
    }

    private void requireActiveEmployee(Connection con, int empId) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement("SELECT status FROM employees WHERE employee_id = ?")) {
            ps.setInt(1, empId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next() || !"ACTIVE".equals(rs.getString(1))) {
                    throw new SecurityException("재직 중인 직원만 휴가를 신청할 수 있습니다.");
                }
            }
        }
    }
}
