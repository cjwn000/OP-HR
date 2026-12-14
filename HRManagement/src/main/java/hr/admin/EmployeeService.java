package hr.admin;

import hr.db.DBConnection;
import hr.dto.EmployeeDTO;
import hr.dao.EmployeeResignationDAO;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;

/**
 * 직원·최초 기본급 이력·로그인 계정을 등록하는 서비스. 세 INSERT에 같은 연결을 사용하고, 오류가 발생하면 롤백한다.
 */
public class EmployeeService {

    /** 직원을 등록하고 생성된 ID로 기본급 이력과 계정을 연결한다. 세 저장이 모두 성공하면 커밋한다. */
    public void register(
            EmployeeDTO employee,
            BigDecimal baseSalary,
            String username,
            String passwordHash
    ) throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            // 직원, 기본급 이력, 계정이 모두 저장된 시점에만 커밋한다.
            conn.setAutoCommit(false);

            try {
                int employeeId = insertEmployee(conn, employee);
                insertSalaryHistory(conn, employeeId, employee, baseSalary);
                insertAccount(conn, employeeId, username, passwordHash);
                conn.commit();
            } catch (SQLException | RuntimeException exception) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackException) {
                    exception.addSuppressed(rollbackException);
                }
                throw exception;
            }
        }
    }

    /** 직원 정보를 재직 상태로 저장하고 DB에서 생성한 직원 ID를 반환한다. */
    private int insertEmployee(Connection conn, EmployeeDTO employee)
            throws SQLException {
        String sql = """
                INSERT INTO employees (
                    employee_no, name, phone, email, hire_date,
                    contract_start, contract_end, dept_id, position_id,
                    employment_type_id, status
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE')
                """;

        try (PreparedStatement ps =
                     conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, employee.getEmployeeNo());
            ps.setString(2, employee.getName());
            ps.setString(3, employee.getPhone());
            ps.setString(4, employee.getEmail());
            ps.setObject(5, employee.getHireDate(), Types.DATE);
            ps.setObject(6, employee.getContractStart(), Types.DATE);
            ps.setObject(7, employee.getContractEnd(), Types.DATE);
            ps.setInt(8, employee.getDeptId());
            ps.setInt(9, employee.getPositionId());
            ps.setInt(10, employee.getEmploymentTypeId());
            ps.executeUpdate();

            // 기본급 이력과 계정의 외래 키로 사용할 직원 ID를 읽는다.
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("새 직원의 ID를 가져오지 못했습니다.");
                }
                return keys.getInt(1);
            }
        }
    }

    /** 입사일을 최초 기본급의 적용 시작일로 저장한다. */
    private void insertSalaryHistory(
            Connection conn, int employeeId, EmployeeDTO employee,
            BigDecimal baseSalary
    ) throws SQLException {
        String sql = """
                INSERT INTO salary_history (
                    employee_id, base_salary, effective_from, change_reason
                )
                VALUES (?, ?, ?, ?)
                """;

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, employeeId);
            ps.setBigDecimal(2, baseSalary);
            ps.setObject(3, employee.getHireDate(), Types.DATE);
            ps.setString(4, "신규 직원 등록");
            ps.executeUpdate();
        }
    }

    /** 전달받은 비밀번호 해시와 일반 사용자 권한으로 계정을 생성한다. */
    private void insertAccount(
            Connection conn, int employeeId, String username, String passwordHash
    ) throws SQLException {
        String sql = """
                INSERT INTO accounts (
                    employee_id, username, password_hash, role, is_active
                )
                VALUES (?, ?, ?, 'USER', TRUE)
                """;

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, employeeId);
            ps.setString(2, username);
            ps.setString(3, passwordHash);
            ps.executeUpdate();
        }
    }
    /**
     * 퇴사에 필요한 변경을 한 트랜잭션으로 처리한다.
     * 모든 변경이 성공하면 커밋하고, 오류가 발생하면 롤백한다.
     */
    public boolean resign(int employeeId) throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);

            try {
                boolean resigned = new EmployeeResignationDAO()
                        .applyResignation(conn, employeeId);
                conn.commit();
                return resigned;
            } catch (SQLException | RuntimeException exception) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackException) {
                    exception.addSuppressed(rollbackException);
                }
                throw exception;
            }
        }
    }
}