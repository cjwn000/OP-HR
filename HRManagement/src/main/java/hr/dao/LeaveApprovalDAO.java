package hr.dao;

import hr.db.DBConnection;
import hr.dto.LeaveApprovalDTO;
import hr.dto.LeaveApprovalHistoryDTO;
import java.time.LocalDateTime;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** ADM-12 휴가 승인 화면의 조회와 갱신 SQL을 담당한다. */
public class LeaveApprovalDAO {

    /** 승인 대기 신청을 신청 시각 순서로 조회한다. */
    public List<LeaveApprovalDTO> findPending() throws SQLException {
        String sql = """
                SELECT r.leave_id, e.name AS employee_name, t.leave_name,
                       r.start_date, r.end_date, r.reason
                FROM leave_requests r
                JOIN employees e ON e.employee_id = r.employee_id
                JOIN leave_types t ON t.leave_type_id = r.leave_type_id
                WHERE r.status = 'PENDING'
                ORDER BY r.requested_at, r.leave_id
                """;

        List<LeaveApprovalDTO> requests = new ArrayList<>();

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                requests.add(new LeaveApprovalDTO(
                        rs.getInt("leave_id"),
                        rs.getString("employee_name"),
                        rs.getString("leave_name"),
                        rs.getObject("start_date", LocalDate.class),
                        rs.getObject("end_date", LocalDate.class),
                        rs.getString("reason")
                ));
            }
        }

        return requests;
    }

    /** 대기 상태인 신청에만 승인·반려 결과와 처리자를 기록한다. */
    public boolean updateDecision(
            Connection conn, int leaveId, int approverId, boolean approve
    ) throws SQLException {
        String sql = """
                UPDATE leave_requests
                SET status = ?, approver_id = ?, processed_at = CURRENT_TIMESTAMP
                WHERE leave_id = ? AND status = 'PENDING'
                """;

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, approve ? "APPROVED" : "REJECTED");
            ps.setInt(2, approverId);
            ps.setInt(3, leaveId);
            return ps.executeUpdate() == 1;
        }
    }

    /** 승인 기간에 이미 생성된 해당 직원의 근태 행을 휴가로 변경한다. */
    public void markAttendanceAsLeave(Connection conn, int leaveId)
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
    /** 승인·반려가 완료된 신청을 최근 처리순으로 조회한다. */
    public List<LeaveApprovalHistoryDTO> findHistory() throws SQLException {
        String sql = """
            SELECT e.name AS employee_name, t.leave_name,
                   r.start_date, r.end_date, r.reason, r.status,
                   a.name AS approver_name, r.processed_at
            FROM leave_requests r
            JOIN employees e ON e.employee_id = r.employee_id
            JOIN leave_types t ON t.leave_type_id = r.leave_type_id
            LEFT JOIN employees a ON a.employee_id = r.approver_id
            WHERE r.status IN ('APPROVED', 'REJECTED')
            ORDER BY r.processed_at DESC, r.leave_id DESC
            """;

        List<LeaveApprovalHistoryDTO> history = new ArrayList<>();

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                history.add(new LeaveApprovalHistoryDTO(
                        rs.getString("employee_name"),
                        rs.getString("leave_name"),
                        rs.getObject("start_date", LocalDate.class),
                        rs.getObject("end_date", LocalDate.class),
                        rs.getString("reason"),
                        rs.getString("status"),
                        rs.getString("approver_name"),
                        rs.getObject("processed_at", LocalDateTime.class)
                ));
            }
        }

        return history;
    }
}