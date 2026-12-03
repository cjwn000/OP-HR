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

/**
 * positions 테이블의 직급 정보를 조회·저장하는 DAO.
 *
 * 직급명, 기준 기본급, 설명, 활성 상태를 관리한다.
 * 기준 기본급이 비어 있으면 SQL NULL로 저장한다.
 */

public class PositionPanelDAO {

    /** 활성·비활성 부서를 함께 조회하고, 활성 부서를 먼저 반환한다. */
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

    /**
     * 직급을 등록하거나 수정한다.
     *
     * @param position 직급 정보 DTO. 직급 ID가 0이면 신규 등록한다.
     * @throws SQLException DB 연결 또는 SQL 실행 오류
     */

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

    /** 지정한 직급의 활성 상태를 변경하고, 변경된 행이 있으면 true를 반환한다. */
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