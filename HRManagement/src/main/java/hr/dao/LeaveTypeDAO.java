package hr.dao;

import hr.db.DBConnection;
import hr.dto.LeaveTypeDTO;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

public class LeaveTypeDAO {

    public List<LeaveTypeDTO> findAll() throws SQLException {
        String sql = """
                SELECT leave_type_id, leave_name, paid_flag, annual_limit, is_active
                FROM leave_types
                ORDER BY is_active DESC, leave_name
                """;

        List<LeaveTypeDTO> types = new ArrayList<>();

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                types.add(new LeaveTypeDTO(
                        rs.getInt("leave_type_id"),
                        rs.getString("leave_name"),
                        rs.getBoolean("paid_flag"),
                        rs.getBigDecimal("annual_limit"),
                        rs.getBoolean("is_active")
                ));
            }
        }

        return types;
    }

    public void save(LeaveTypeDTO type) throws SQLException {
        boolean inserting = type.leaveTypeId() == 0;
        String sql = inserting
                ? """
                  INSERT INTO leave_types
                      (leave_name, paid_flag, annual_limit, is_active)
                  VALUES (?, ?, ?, TRUE)
                  """
                : """
                  UPDATE leave_types
                  SET leave_name = ?, paid_flag = ?, annual_limit = ?
                  WHERE leave_type_id = ?
                  """;

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, type.leaveName());
            ps.setBoolean(2, type.paid());

            if (type.annualLimit() == null) {
                ps.setNull(3, Types.DECIMAL);
            } else {
                ps.setBigDecimal(3, type.annualLimit());
            }

            if (!inserting) {
                ps.setInt(4, type.leaveTypeId());
            }

            ps.executeUpdate();
        }
    }

    public void setActive(int leaveTypeId, boolean active) throws SQLException {
        String sql = """
                UPDATE leave_types
                SET is_active = ?
                WHERE leave_type_id = ?
                """;

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBoolean(1, active);
            ps.setInt(2, leaveTypeId);
            ps.executeUpdate();
        }
    }
}