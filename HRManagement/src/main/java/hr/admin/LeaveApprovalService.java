package hr.admin;

import hr.dao.LeaveApprovalDAO;
import hr.db.DBConnection;
import hr.dto.LeaveApprovalDTO;
import hr.dto.LeaveApprovalHistoryDTO;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

/** 휴가 승인·반려와 근태 반영을 하나의 트랜잭션으로 처리한다. */
public class LeaveApprovalService {

    private final LeaveApprovalDAO dao = new LeaveApprovalDAO();

    public List<LeaveApprovalDTO> findPending() throws SQLException {
        return dao.findPending();
    }
    public List<LeaveApprovalHistoryDTO> findHistory() throws SQLException {
        return dao.findHistory();
    }

    /**
     * 대기 중인 요청을 처리한다.
     * 이미 처리됐거나 신청이 없으면 false를 반환한다.
     */
    public boolean decide(int leaveId, int approverId, boolean approve)
            throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);

            try {
                boolean changed = dao.updateDecision(
                        conn, leaveId, approverId, approve
                );

                // 승인에 성공했을 때만 같은 연결로 근태를 변경한다.
                if (changed && approve) {
                    dao.markAttendanceAsLeave(conn, leaveId);
                }

                conn.commit();
                return changed;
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
}