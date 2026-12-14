package hr.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

/**
 * 직원 퇴사에 필요한 테이블을 갱신한다.
 * 모든 SQL은 서비스에서 전달받은 같은 연결로 실행한다.
 */
public class EmployeeResignationDAO {

    public boolean applyResignation(Connection conn, int employeeId)
            throws SQLException {
        int updated = update(conn, """
                UPDATE employees
                SET status = 'RESIGNED'
                WHERE employee_id = ?
                  AND status IN ('ACTIVE', 'ON_LEAVE')
                """, employeeId);

        // 이미 퇴사했거나 대상 직원이 없으면 후속 처리를 하지 않는다.
        if (updated == 0) {
            return false;
        }

        update(conn, """
                UPDATE accounts
                SET is_active = FALSE
                WHERE employee_id = ?
                """, employeeId);

        update(conn, """
                UPDATE salary_history
                SET effective_to = CURRENT_DATE
                WHERE employee_id = ?
                  AND effective_from <= CURRENT_DATE
                  AND (effective_to IS NULL OR effective_to > CURRENT_DATE)
                """, employeeId);

        update(conn, """
                UPDATE employee_allowances
                SET effective_to = CASE
                        WHEN effective_from <= CURRENT_DATE
                             AND (effective_to IS NULL OR effective_to > CURRENT_DATE)
                        THEN CURRENT_DATE
                        ELSE effective_to
                    END,
                    is_active = FALSE
                WHERE employee_id = ?
                  AND is_active = TRUE
                """, employeeId);

        update(conn, """
                UPDATE leave_requests
                SET status = 'CANCELED', processed_at = CURRENT_TIMESTAMP
                WHERE employee_id = ?
                  AND status = 'PENDING'
                """, employeeId);

        return true;
    }

    private int update(Connection conn, String sql, int employeeId)
            throws SQLException {
        try (PreparedStatement statement = conn.prepareStatement(sql)) {
            statement.setInt(1, employeeId);
            return statement.executeUpdate();
        }
    }
}