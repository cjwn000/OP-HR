package hr.admin;

import hr.db.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * 대기 중인 휴가 신청을 조회하고 승인·반려를 처리한다.
 * 승인과 근태 갱신에는 같은 DB 연결을 사용한다.
 */
public class LeaveApprovalService {

    public record PendingLeave(
            int id, String employeeName, String leaveName,
            LocalDate startDate, LocalDate endDate, String reason
    ) {}

    public List<PendingLeave> findPending() throws SQLException {
        String sql = """
                SELECT r.leave_id, e.name, t.leave_name,
                       r.start_date, r.end_date, r.reason
                FROM leave_requests r
                JOIN employees e ON e.employee_id = r.employee_id
                JOIN leave_types t ON t.leave_type_id = r.leave_type_id
                WHERE r.status = 'PENDING'
                ORDER BY r.requested_at, r.leave_id
                """;

        List<PendingLeave> requests = new ArrayList<>();

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                requests.add(new PendingLeave(
                        rs.getInt("leave_id"),
                        rs.getString("name"),
                        rs.getString("leave_name"),
                        rs.getObject("start_date", LocalDate.class),
                        rs.getObject("end_date", LocalDate.class),
                        rs.getString("reason")
                ));
            }
        }

        return requests;
    }

    /**
     * 아직 대기 중인 요청만 처리한다.
     * 다른 관리자가 먼저 처리했다면 false를 반환한다.
     */
    public boolean decide(int leaveId, int approverId, boolean approve)
            throws SQLException {
        String decisionSql = """
                UPDATE leave_requests
                SET status = ?, approver_id = ?, processed_at = CURRENT_TIMESTAMP
                WHERE leave_id = ? AND status = 'PENDING'
                """;

        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);

            try {
                int changed;
                try (PreparedStatement ps = conn.prepareStatement(decisionSql)) {
                    ps.setString(1, approve ? "APPROVED" : "REJECTED");
                    ps.setInt(2, approverId);
                    ps.setInt(3, leaveId);
                    changed = ps.executeUpdate();
                }

                if (changed == 1 && approve) {
                    markAttendanceAsLeave(conn, leaveId);
                }

                conn.commit();
                return changed == 1;
            } catch (SQLException | RuntimeException exception) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackError) {
                    exception.addSuppressed(rollbackError);
                }
                throw exception;
            }
        }
    }

    /** 신청 기간에 이미 생성된 해당 직원의 근태 행을 변경한다. */
    private void markAttendanceAsLeave(Connection conn, int leaveId)
            throws SQLException {
        String sql = """
                UPDATE attendance a
                JOIN leave_requests r ON r.employee_id = a.employee_id
                SET a.status = 'LEAVE'
                WHERE r.leave_id = ?
                  AND a.work_date BETWEEN r.start_date AND r.end_date
                """;

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, leaveId);
            ps.executeUpdate();
        }
    }
}