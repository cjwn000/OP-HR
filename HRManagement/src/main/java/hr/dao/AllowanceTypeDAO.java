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

/**
 * allowance_types 테이블의 급여 기준 항목을 조회·저장하는 DAO.
 *
 * 항목명, 계산 방식, 기본 금액, 배율, 과세 여부와 활성 상태를 관리한다.
 * 직원별 수당과 급여 상세에서 해당 항목을 참조하는지도 조회한다.
 */

public class AllowanceTypeDAO {

    /** 활성·비활성 기준 항목을 함께 조회한다. */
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
    /**
     * 급여 기준 항목을 등록하거나 수정한다.
     *
     * @param item 기준 항목 DTO. 항목 ID가 0이면 신규 등록한다.
     * @throws SQLException DB 연결 또는 SQL 실행 오류
     */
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

    /**
     * 기준 항목이 직원별 수당과 급여 상세에서 참조되는지 확인한다.
     *
     * @param id 확인할 기준 항목의 고유번호
     * @return 두 테이블의 참조 여부를 각각 담은 결과
     * @throws SQLException DB 연결 또는 SQL 실행 오류
     */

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