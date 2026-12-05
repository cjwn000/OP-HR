package hr.dao;

import hr.db.DBConnection;
import hr.dto.DepartmentDTO;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * departments 테이블의 부서 정보를 조회·저장하는 DAO.
 *
 * 부서명, 설명, 활성 상태를 관리한다.
 * 부서의 활성 상태는 is_active 컬럼에 저장한다.
 */

public class DepartmentDAO {
    /** 활성·비활성 부서를 함께 조회하고, 활성 부서를 먼저 반환한다. */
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

    /**
     * 부서를 등록하거나 수정한다.
     *
     * @param department 부서 정보 DTO. 부서 ID가 0이면 신규 등록한다.
     * @throws SQLException DB 연결 또는 SQL 실행 오류
     */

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

    /** 지정한 부서의 is_active를 변경한다. */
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