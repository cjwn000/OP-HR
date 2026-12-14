package hr.dao;

import hr.db.DBConnection;
import hr.dto.PositionPanelDTO;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

public class PositionPanelDAO {

    public List<PositionPanelDTO> findAll() throws SQLException {
        String sql = """
                SELECT position_id, position_name, base_salary,
                       description, is_active
                FROM positions
                ORDER BY is_active DESC, position_name
                """;

        List<PositionPanelDTO> positions = new ArrayList<>();

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                positions.add(new PositionPanelDTO(
                        rs.getInt("position_id"),
                        rs.getString("position_name"),
                        rs.getBigDecimal("base_salary"),
                        rs.getString("description"),
                        rs.getBoolean("is_active")
                ));
            }
        }

        return positions;
    }

    public void save(PositionPanelDTO position) throws SQLException {
        boolean registering = position.positionId() == 0;

        String sql = registering
                ? """
                  INSERT INTO positions
                      (position_name, base_salary, description, is_active)
                  VALUES (?, ?, ?, TRUE)
                  """
                : """
                  UPDATE positions
                  SET position_name = ?, base_salary = ?, description = ?
                  WHERE position_id = ?
                  """;

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, position.positionName());

            BigDecimal salary = position.baseSalary();
            if (salary == null) {
                ps.setNull(2, Types.DECIMAL);
            } else {
                ps.setBigDecimal(2, salary);
            }

            ps.setString(3, position.description());

            if (!registering) {
                ps.setInt(4, position.positionId());
            }

            ps.executeUpdate();
        }
    }

    public boolean setActive(int positionId, boolean active) throws SQLException {
        String sql = """
                UPDATE positions
                SET is_active = ?
                WHERE position_id = ? AND is_active <> ?
                """;

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBoolean(1, active);
            ps.setInt(2, positionId);
            ps.setBoolean(3, active);
            return ps.executeUpdate() == 1;
        }
    }
}