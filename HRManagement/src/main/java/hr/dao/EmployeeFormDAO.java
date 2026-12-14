package hr.dao;

import hr.db.DBConnection;
import hr.dto.EmployeeFormDTO;
import hr.dto.ReferenceOptionDTO;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

/**
 * ADM-03 직원 등록·수정 폼에서 사용하는 DAO.
 *
 * 부서·직급·고용형태 콤보박스에 필요한 ID와 이름을 조회하고,
 * 수정 폼에서 전달받은 직원 기본정보를 저장한다.
 *
 * SQL 실행에는 PreparedStatement를 사용하고,
 * 연결과 조회 결과는 try-with-resources로 정리한다.
 */
public class EmployeeFormDAO {

    /**
     * 활성 부서와 직원이 현재 소속된 부서를 조회한다.
     *
     * @param currentId 현재 부서 ID. 신규 등록이면 0
     * @return 부서 선택지 목록
     * @throws SQLException DB 연결 또는 SQL 실행 오류
     */
    public List<ReferenceOptionDTO> findDepartmentOptions(int currentId)
            throws SQLException {
        return findReferenceOptions("""
                SELECT dept_id, dept_name
                FROM departments
                WHERE is_active = TRUE OR dept_id = ?
                ORDER BY dept_name
                """, currentId);
    }

    /**
     * 활성 직급과 직원의 현재 직급을 조회한다.
     *
     * @param currentId 현재 직급 ID. 신규 등록이면 0
     * @return 직급 선택지 목록
     * @throws SQLException DB 연결 또는 SQL 실행 오류
     */
    public List<ReferenceOptionDTO> findPositionOptions(int currentId)
            throws SQLException {
        return findReferenceOptions("""
                SELECT position_id, position_name
                FROM positions
                WHERE is_active = TRUE OR position_id = ?
                ORDER BY position_name
                """, currentId);
    }

    /**
     * 활성 고용형태와 직원의 현재 고용형태를 조회한다.
     *
     * @param currentId 현재 고용형태 ID. 신규 등록이면 0
     * @return 고용형태 선택지 목록
     * @throws SQLException DB 연결 또는 SQL 실행 오류
     */
    public List<ReferenceOptionDTO> findEmploymentTypeOptions(int currentId)
            throws SQLException {
        return findReferenceOptions("""
                SELECT employment_type_id, type_name
                FROM employment_types
                WHERE is_active = TRUE OR employment_type_id = ?
                ORDER BY type_name
                """, currentId);
    }

    /**
     * 기준정보 조회 결과의 ID와 이름을 콤보박스용 DTO에 담는다.
     *
     * @param sql 첫 번째 컬럼에 ID, 두 번째 컬럼에 이름을 반환하는 SELECT 문
     * @param currentId 수정 시 목록에 포함할 기존 기준정보 ID
     * @return 기준정보 선택지 목록. 결과가 없으면 빈 리스트
     * @throws SQLException DB 연결 또는 SQL 실행 오류
     */
    private List<ReferenceOptionDTO> findReferenceOptions(String sql, int currentId)
            throws SQLException {
        List<ReferenceOptionDTO> options = new ArrayList<>();

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            // 기존 선택 항목이 비활성 상태여도 수정 폼에서 표시할 수 있다.
            ps.setInt(1, currentId);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    options.add(new ReferenceOptionDTO(
                            rs.getInt(1),
                            rs.getString(2)
                    ));
                }
            }
        }

        return options;
    }

    /**
     * 기존 직원의 기본정보, 계약기간, 소속 정보를 수정한다.
     *
     * @param employee 직원 ID와 수정할 값을 담은 폼 DTO
     * @return UPDATE가 보고한 행 수가 1이면 true
     * @throws SQLException DB 연결 또는 SQL 실행 오류
     */
    public boolean updateEmployee(EmployeeFormDTO employee) throws SQLException {
        String sql = """
                UPDATE employees
                SET name = ?, phone = ?, email = ?, hire_date = ?,
                    contract_start = ?, contract_end = ?, dept_id = ?,
                    position_id = ?, employment_type_id = ?
                WHERE employee_id = ?
                  AND status <> 'RESIGNED'
                """;

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            // 폼의 입력값을 SET 절에 나온 순서대로 설정한다.
            ps.setString(1, employee.name());
            ps.setString(2, employee.phone());
            ps.setString(3, employee.email());
            ps.setObject(4, employee.hireDate(), Types.DATE);
            ps.setObject(5, employee.contractStart(), Types.DATE);
            ps.setObject(6, employee.contractEnd(), Types.DATE);
            ps.setInt(7, employee.deptId());
            ps.setInt(8, employee.positionId());
            ps.setInt(9, employee.employmentTypeId());

            // 사번은 폼에서 읽기 전용으로 표시하고, 수정 대상은 직원 ID로 찾는다.
            ps.setInt(10, employee.employeeId());

            return ps.executeUpdate() == 1;
        }
    }
}