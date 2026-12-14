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

/**
 * leave_types 테이블의 휴가 유형을 조회·저장하는 DAO.
 *
 * 유형명, 유급 여부, 연간 한도, 활성 상태를 관리한다.
 * 연간 한도가 비어 있으면 SQL NULL로 저장한다.
 */

public class LeaveTypeDAO {
    /** 활성·비활성 부서를 함께 조회하고, 활성 부서를 먼저 반환한다. */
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

    /**
     * 휴가 유형을 등록하거나 수정한다.
     *
     * @param type 휴가 유형 DTO. 유형 ID가 0이면 신규 등록한다.
     * @throws SQLException DB 연결 또는 SQL 실행 오류
     */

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

    /** 지정한 휴가 유형의 활성 상태를 변경한다. */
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