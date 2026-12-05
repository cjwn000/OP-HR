package hr.dao;

import hr.db.DBConnection;
import hr.dto.EmploymentTypeDTO;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/** 고용형태 정보의 조회, 등록, 수정 및 활성 상태 변경을 처리한다. */
public class EmploymentTypeDAO {
    public List<EmploymentTypeDTO> findAll(String keyword) throws SQLException {
        String sql = """
                SELECT employment_type_id, type_name, pay_type, default_contract_months,
                       description, is_active,
                       (SELECT COUNT(*) FROM employees r WHERE r.employment_type_id=t.employment_type_id) AS usage_count
                FROM employment_types t
                WHERE type_name LIKE ? OR pay_type LIKE ?
                ORDER BY is_active DESC, type_name
                """;
        List<EmploymentTypeDTO> result = new ArrayList<>();
        String like = "%" + (keyword == null ? "" : keyword.strip()) + "%";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, like);
            ps.setString(2, like);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int months = rs.getInt("default_contract_months");
                    Integer contractMonths = rs.wasNull() ? null : months;
                    result.add(new EmploymentTypeDTO(
                            rs.getInt("employment_type_id"), rs.getString("type_name"),
                            rs.getString("pay_type"), contractMonths,
                            rs.getString("description"), rs.getBoolean("is_active"), rs.getLong("usage_count")));
                }
            }
        }
        return result;
    }

    /** 해당 고용형태를 참조하는 직원 목록을 조회한다. */
    public List<hr.dto.EmploymentEmployeeDTO> findEmployees(int id) throws SQLException {
        String sql = "SELECT employee_no, name, status FROM employees WHERE employment_type_id=? ORDER BY employee_no";
        List<hr.dto.EmploymentEmployeeDTO> result = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) result.add(new hr.dto.EmploymentEmployeeDTO(rs.getString(1), rs.getString(2), rs.getString(3)));
            }
        }
        return result;
    }

    public void save(EmploymentTypeDTO item) throws SQLException {
        boolean insert = item.id() == 0;
        String sql = insert ? """
                INSERT INTO employment_types
                    (type_name, pay_type, default_contract_months, description)
                VALUES (?, ?, ?, ?)
                """ : """
                UPDATE employment_types
                SET type_name=?, pay_type=?, default_contract_months=?, description=?
                WHERE employment_type_id=?
                """;
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, item.name());
            ps.setString(2, item.payType());
            if (item.contractMonths() == null) ps.setNull(3, Types.INTEGER);
            else ps.setInt(3, item.contractMonths());
            ps.setString(4, item.description());
            if (!insert) ps.setInt(5, item.id());
            ps.executeUpdate();
        }
    }

    public void setActive(int id, boolean active) throws SQLException {
        String sql = "UPDATE employment_types SET is_active=? WHERE employment_type_id=?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBoolean(1, active);
            ps.setInt(2, id);
            ps.executeUpdate();
        }
    }
}
