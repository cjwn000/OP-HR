package hr.dao;

import hr.db.DBConnection;
import hr.dto.AllowanceTypeDTO;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

public class AllowanceTypeDAO {

    public List<AllowanceTypeDTO> findAll() throws SQLException {
        String sql = """
                SELECT allowance_type_id, allowance_name, calculation_type,
                       default_amount, multiplier, taxable_flag, description, is_active
                FROM allowance_types
                ORDER BY is_active DESC, allowance_name
                """;

        List<AllowanceTypeDTO> items = new ArrayList<>();

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                items.add(new AllowanceTypeDTO(
                        rs.getInt("allowance_type_id"),
                        rs.getString("allowance_name"),
                        rs.getString("calculation_type"),
                        rs.getBigDecimal("default_amount"),
                        rs.getBigDecimal("multiplier"),
                        rs.getBoolean("taxable_flag"),
                        rs.getString("description"),
                        rs.getBoolean("is_active")
                ));
            }
        }

        return items;
    }

    public void save(AllowanceTypeDTO item) throws SQLException {
        boolean inserting = item.id() == 0;

        String sql = inserting
                ? """
                  INSERT INTO allowance_types (
                      allowance_name, calculation_type, default_amount,
                      multiplier, taxable_flag, description, is_active
                  ) VALUES (?, ?, ?, ?, ?, ?, TRUE)
                  """
                : """
                  UPDATE allowance_types
                  SET allowance_name = ?, calculation_type = ?, default_amount = ?,
                      multiplier = ?, taxable_flag = ?, description = ?
                  WHERE allowance_type_id = ?
                  """;

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, item.name());
            ps.setString(2, item.calculationType());
            ps.setObject(3, item.defaultAmount(), Types.DECIMAL);
            ps.setObject(4, item.multiplier(), Types.DECIMAL);
            ps.setBoolean(5, item.taxable());
            ps.setString(6, item.description());

            if (!inserting) {
                ps.setInt(7, item.id());
            }

            ps.executeUpdate();
        }
    }

    public record Usage(boolean employeeAllowance, boolean payrollDetail) {}

    public Usage findUsage(int id) throws SQLException {
        String sql = """
                SELECT
                    EXISTS (
                        SELECT 1 FROM employee_allowances
                        WHERE allowance_type_id = ?
                    ) AS used_by_employee,
                    EXISTS (
                        SELECT 1 FROM payroll_details
                        WHERE allowance_type_id = ?
                    ) AS used_by_payroll
                """;

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.setInt(2, id);

            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new SQLException("항목의 사용 여부를 조회하지 못했습니다.");
                }

                return new Usage(
                        rs.getBoolean("used_by_employee"),
                        rs.getBoolean("used_by_payroll")
                );
            }
        }
    }

    public void setActive(int id, boolean active) throws SQLException {
        String sql = """
                UPDATE allowance_types
                SET is_active = ?
                WHERE allowance_type_id = ?
                """;

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBoolean(1, active);
            ps.setInt(2, id);
            ps.executeUpdate();
        }
    }
}