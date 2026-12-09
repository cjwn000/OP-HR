package hr.dao;

import hr.db.DBConnection;
import hr.dto.DepartmentDTO;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/** 부서 정보를 조회·저장하고 활성 상태를 관리한다. */
public class DepartmentDAO {

    /** 활성 부서를 먼저 표시하고, 같은 상태에서는 부서명순으로 정렬한다. */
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

    /** ID가 0이면 활성 부서로 등록하고, 기존 ID가 있으면 이름과 설명을 수정한다. */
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

    /** 재활성화는 바로 처리하고, 비활성화에는 소속 직원 조건을 적용한다. */
    public void setActive(int deptId, boolean active) throws SQLException {
        if (!active) {
            if (!deactivateIfUnused(deptId)) {
                throw new SQLException(
                        "재직·휴직 직원이 있거나 부서 상태가 이미 변경되어 비활성화할 수 없습니다.",
                        "45000"
                );
            }
            return;
        }

        String sql = "UPDATE departments SET is_active = TRUE WHERE dept_id = ?";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, deptId);
            ps.executeUpdate();
        }
    }

    /** 소속 재직·휴직 직원이 없는 활성 부서만 비활성화한다. */
    public boolean deactivateIfUnused(int deptId) throws SQLException {
        String sql = """
                UPDATE departments
                SET is_active = FALSE
                WHERE dept_id = ?
                  AND is_active = TRUE
                  AND NOT EXISTS (
                      SELECT 1
                      FROM employees
                      WHERE dept_id = ?
                        AND status IN ('ACTIVE', 'ON_LEAVE')
                  )
                """;

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, deptId);
            ps.setInt(2, deptId);
            return ps.executeUpdate() == 1;
        }
    }
}