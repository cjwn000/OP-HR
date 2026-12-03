package hr.admin;

import hr.db.DBConnection;
import hr.dto.EmployeeDTO;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;

public class EmployeeService {

    public void register(
            EmployeeDTO employee,
            BigDecimal baseSalary,
            String username,
            String passwordHash
    ) throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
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

            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("새 직원의 ID를 가져오지 못했습니다.");
                }
                return keys.getInt(1);
            }
        }
    }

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
}