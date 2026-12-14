package hr.dao;

import hr.db.DBConnection;
import hr.dto.EmployeeListDTO;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * ADM-02 직원 목록·검색 화면에서 사용하는 조회 전용 DAO.
 *
 * 직원 목록을 조회하고, 검색 필터에 사용할 활성 부서·직급·고용형태를
 * 데이터베이스에서 가져온다.
 *
 * SQL 실행에는 PreparedStatement를 사용하며,
 * JDBC 자원은 try-with-resources로 정리한다.

 * 전체 직원을 사번순으로 조회한다.
 *
 * 부서·직급·고용형태 테이블을 조인해 화면에 표시할 이름을 가져온다.
 * 퇴사자와 비활성 기준정보를 참조하는 직원도 목록에 포함한다.
 *
 * @return 직원 목록 DTO, 조회 결과가 없으면 빈 리스트
 * @throws SQLException DB 연결 또는 SQL 실행 오류
 */
public class EmployeeListDAO {

    /** 활성·비활성 부서를 함께 조회하고, 활성 부서를 먼저 반환한다. */
    public List<EmployeeListDTO> findAllForList() throws SQLException {

        // 직원 정보와 목록에 표시할 부서명·직급명·고용형태명을 조회한다.
        String sql = """
                SELECT e.employee_id, e.employee_no, e.name,
                       d.dept_name, p.position_name, t.type_name,
                       e.phone, e.hire_date, e.contract_end, e.status
                FROM employees e
                LEFT JOIN departments d ON d.dept_id = e.dept_id
                LEFT JOIN positions p ON p.position_id = e.position_id
                LEFT JOIN employment_types t
                    ON t.employment_type_id = e.employment_type_id
                ORDER BY e.employee_no
                """;

        List<EmployeeListDTO> employees = new ArrayList<>();

        // 데이터베이스 연결을 열고 SELECT를 실행한다.
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            // 조회 결과 한 행을 직원 목록 DTO 하나로 변환한다.
            while (rs.next()) {
                EmployeeListDTO employee = new EmployeeListDTO(
                        rs.getInt("employee_id"),
                        rs.getString("employee_no"),
                        rs.getString("name"),
                        rs.getString("dept_name"),
                        rs.getString("position_name"),
                        rs.getString("type_name"),
                        rs.getString("phone"),
                        rs.getObject("hire_date", LocalDate.class),
                        rs.getObject("contract_end", LocalDate.class),
                        rs.getString("status")
                );

                employees.add(employee);
            }
        }

        return employees;
    }

    /**
     * 부서 필터에 표시할 활성 부서명을 조회한다.
     *
     * @return 부서명 목록
     * @throws SQLException DB 연결 또는 SQL 실행 오류
     */
    public List<String> findActiveDepartmentNames() throws SQLException {
        return findNames("""
                SELECT dept_name
                FROM departments
                WHERE is_active = TRUE
                ORDER BY dept_name
                """);
    }

    /**
     * 직급 필터에 표시할 활성 직급명을 조회한다.
     *
     * @return 직급명 목록
     * @throws SQLException DB 연결 또는 SQL 실행 오류
     */
    public List<String> findActivePositionNames() throws SQLException {
        return findNames("""
                SELECT position_name
                FROM positions
                WHERE is_active = TRUE
                ORDER BY position_name
                """);
    }

    /**
     * 고용형태 필터에 표시할 활성 고용형태명을 조회한다.
     *
     * @return 고용형태명 목록
     * @throws SQLException DB 연결 또는 SQL 실행 오류
     */
    public List<String> findActiveEmploymentTypeNames() throws SQLException {
        return findNames("""
                SELECT type_name
                FROM employment_types
                WHERE is_active = TRUE
                ORDER BY type_name
                """);
    }

    /**
     * 부서·직급·고용형태 필터에서 공통으로 사용하는 이름 조회 메서드.
     *
     * @param sql 이름 컬럼을 조회하는 SELECT 문
     * @return 조회한 이름 목록, 조회 결과가 없으면 빈 리스트
     * @throws SQLException DB 연결 또는 SQL 실행 오류
     */
    private List<String> findNames(String sql) throws SQLException {
        List<String> names = new ArrayList<>();

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            // 세 필터의 SQL은 모두 첫 번째 컬럼에 표시할 이름을 반환한다.
            while (rs.next()) {
                names.add(rs.getString(1));
            }
        }

        return names;
    }
}