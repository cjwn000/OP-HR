package hr.dao;

import hr.db.DBConnection;
import hr.dto.ReferenceOptionDTO;
import hr.dto.SalaryHistoryDTO;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/** 기본급 이력의 조회와 신규 등록을 처리한다. */
public class SalaryHistoryDAO {
    public List<SalaryHistoryDTO> findAll(String keyword) throws SQLException {
        String sql = """
                SELECT s.salary_history_id, s.employee_id, e.employee_no, e.name,
                       s.base_salary, s.effective_from, s.effective_to, s.change_reason,
                       p.position_name, t.type_name, t.pay_type,
                       (SELECT COUNT(*) FROM payroll pay WHERE pay.employee_id=e.employee_id
                        AND pay.status IN ('CONFIRMED', 'PAID')) AS confirmed_count
                FROM salary_history s
                JOIN employees e ON e.employee_id=s.employee_id
                JOIN positions p ON p.position_id=e.position_id
                JOIN employment_types t ON t.employment_type_id=e.employment_type_id
                WHERE e.employee_no LIKE ? OR e.name LIKE ?
                ORDER BY e.employee_no, s.effective_from DESC, s.salary_history_id DESC
                """;
        List<SalaryHistoryDTO> result = new ArrayList<>();
        String like = "%" + (keyword == null ? "" : keyword.strip()) + "%";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, like);
            ps.setString(2, like);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Date end = rs.getDate("effective_to");
                    result.add(new SalaryHistoryDTO(rs.getInt("salary_history_id"),
                            rs.getInt("employee_id"), rs.getString("employee_no"),
                            rs.getString("name"), rs.getBigDecimal("base_salary"),
                            rs.getDate("effective_from").toLocalDate(),
                            end == null ? null : end.toLocalDate(), rs.getString("change_reason"),
                            rs.getString("position_name"), rs.getString("type_name"),
                            rs.getString("pay_type"), rs.getLong("confirmed_count")));
                }
            }
        }
        return result;
    }

    public List<ReferenceOptionDTO> findEmployees() throws SQLException {
        String sql = "SELECT e.employee_id, CONCAT(e.employee_no, ' ', e.name, ' / ', p.position_name, ' / ', t.pay_type) AS display_name FROM employees e JOIN positions p ON p.position_id=e.position_id JOIN employment_types t ON t.employment_type_id=e.employment_type_id ORDER BY e.employee_no";
        List<ReferenceOptionDTO> result = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) result.add(new ReferenceOptionDTO(
                    rs.getInt("employee_id"), rs.getString("display_name")));
        }
        return result;
    }

    public void insert(SalaryHistoryDTO item) throws SQLException {
        String sql = """
                INSERT INTO salary_history
                    (employee_id, base_salary, effective_from, effective_to, change_reason)
                VALUES (?, ?, ?, ?, ?)
                """;
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, item.employeeId());
            ps.setBigDecimal(2, item.baseSalary());
            ps.setDate(3, Date.valueOf(item.effectiveFrom()));
            if (item.effectiveTo() == null) ps.setNull(4, Types.DATE);
            else ps.setDate(4, Date.valueOf(item.effectiveTo()));
            ps.setString(5, item.reason());
            ps.executeUpdate();
        }
    }
}
