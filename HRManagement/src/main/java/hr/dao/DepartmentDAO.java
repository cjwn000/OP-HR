package hr.dao;

import hr.db.DBConnection;
import hr.dto.DepartmentDTO;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class DepartmentDAO {

    public List<DepartmentDTO> findAll() throws SQLException {
        String sql = """
                SELECT dept_id, dept_name, description, is_active
                FROM departments
                ORDER BY is_active DESC, dept_name
                """;

        List<DepartmentDTO> departments = new ArrayList<>();

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                departments.add(new DepartmentDTO(
                        rs.getInt("dept_id"),
                        rs.getString("dept_name"),
                        rs.getString("description"),
                        rs.getBoolean("is_active")
                ));
            }
        }

        return departments;
    }

    public void save(DepartmentDTO department) throws SQLException {
        boolean registering = department.deptId() == 0;

        String sql = registering
                ? """
                  INSERT INTO departments (dept_name, description, is_active)
                  VALUES (?, ?, TRUE)
                  """
                : """
                  UPDATE departments
                  SET dept_name = ?, description = ?
                  WHERE dept_id = ?
                  """;

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, department.deptName());
            ps.setString(2, department.description());

            if (!registering) {
                ps.setInt(3, department.deptId());
            }

            ps.executeUpdate();
        }
    }

    public void setActive(int deptId, boolean active) throws SQLException {
        String sql = """
                UPDATE departments
                SET is_active = ?
                WHERE dept_id = ?
                """;

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setBoolean(1, active);
            ps.setInt(2, deptId);
            ps.executeUpdate();
        }
    }
}