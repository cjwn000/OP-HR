
package hr.dao;

import hr.db.DBConnection;
import hr.dto.EmployeeDTO;
import hr.dto.EmployeeListDTO;
import java.util.ArrayList;
import java.util.List;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;

/**
 * employees 테이블 DAO.
 *
 * 직원의 employee_id를 이용하여
 * 직원 상세 정보를 조회하는 역할을 담당한다.
 *
 * 추후 직원 등록, 수정, 검색 등의 메서드를 추가할 수 있다.
 *
 * SQL은 DAO에서만 작성하며
 * PreparedStatement와 try-with-resources를 사용한다.
 */
public class EmployeeDAO {

    /**
     * 직원 ID를 이용한 직원 상세 정보 조회.
     *
     * @param employeeId 조회할 직원의 ID
     * @return 직원 정보 DTO, 조회 결과가 없으면 null
     * @throws SQLException DB 연결 또는 SQL 실행 오류
     */
    public EmployeeDTO findById(int employeeId)
            throws SQLException {

        // 직원 ID가 일치하는 한 명의 직원 조회
        String sql =
                "SELECT * FROM employees WHERE employee_id = ?";

        // 데이터베이스 연결 및 SQL 객체 준비
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps =
                     conn.prepareStatement(sql)) {

            // 첫 번째 ?에 직원 ID 설정
            ps.setInt(1, employeeId);

            // SELECT 실행
            try (ResultSet rs = ps.executeQuery()) {

                // 결과가 없으면 null 반환
                if (!rs.next()) {
                    return null;
                }

                // DB 결과를 담을 EmployeeDTO 생성
                EmployeeDTO e = new EmployeeDTO();

                // 직원 고유번호
                e.setEmployeeId(
                        rs.getInt("employee_id"));

                // 사번
                e.setEmployeeNo(
                        rs.getString("employee_no"));

                // 이름
                e.setName(
                        rs.getString("name"));

                // 전화번호
                e.setPhone(
                        rs.getString("phone"));

                // 이메일
                e.setEmail(
                        rs.getString("email"));

                // 입사일
                e.setHireDate(
                        rs.getObject(
                                "hire_date",
                                LocalDate.class));

                // 계약 시작일
                e.setContractStart(
                        rs.getObject(
                                "contract_start",
                                LocalDate.class));

                // 계약 종료일
                e.setContractEnd(
                        rs.getObject(
                                "contract_end",
                                LocalDate.class));

                // 고용형태
                e.setEmploymentTypeId(
                        rs.getInt("employment_type_id"));

                // 부서
                e.setDeptId(
                        rs.getInt("dept_id"));

                // 직급
                e.setPositionId(
                        rs.getInt("position_id"));

                // 재직상태
                e.setStatus(
                        rs.getString("status"));

                // 완성된 직원 DTO 반환
                return e;
            }
        }
    }
    public List<EmployeeListDTO> findAllForList() throws SQLException {
        String sql = """
            SELECT e.employee_id, e.employee_no, e.name, e.phone,
                   e.hire_date, e.contract_end, e.status,
                   d.dept_name, p.position_name, t.type_name
            FROM employees e
            LEFT JOIN departments d ON e.dept_id = d.dept_id
            LEFT JOIN positions p ON e.position_id = p.position_id
            LEFT JOIN employment_types t
                   ON e.employment_type_id = t.employment_type_id
            ORDER BY e.employee_no
            """;

        List<EmployeeListDTO> employees = new ArrayList<>();

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                employees.add(new EmployeeListDTO(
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
                ));
            }
        }

        return employees;
    }

    public List<String> findActiveDepartmentNames() throws SQLException {
        return findNames("""
            SELECT dept_name FROM departments
            WHERE is_active = TRUE ORDER BY dept_name
            """);
    }

    public List<String> findActivePositionNames() throws SQLException {
        return findNames("""
            SELECT position_name FROM positions
            WHERE is_active = TRUE ORDER BY position_name
            """);
    }

    public List<String> findActiveEmploymentTypeNames() throws SQLException {
        return findNames("""
            SELECT type_name FROM employment_types
            WHERE is_active = TRUE ORDER BY type_name
            """);
    }

    private List<String> findNames(String sql) throws SQLException {
        List<String> names = new ArrayList<>();

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                names.add(rs.getString(1));
            }
        }

        return names;
    }
    public record ReferenceOption(int id, String name) {
        @Override
        public String toString() {
            return name;
        }
    }

    public List<ReferenceOption> findDepartmentOptions(int currentId)
            throws SQLException {
        return findReferenceOptions("""
            SELECT dept_id, dept_name
            FROM departments
            WHERE is_active = TRUE OR dept_id = ?
            ORDER BY dept_name
            """, currentId);
    }

    public List<ReferenceOption> findPositionOptions(int currentId)
            throws SQLException {
        return findReferenceOptions("""
            SELECT position_id, position_name
            FROM positions
            WHERE is_active = TRUE OR position_id = ?
            ORDER BY position_name
            """, currentId);
    }

    public List<ReferenceOption> findEmploymentTypeOptions(int currentId)
            throws SQLException {
        return findReferenceOptions("""
            SELECT employment_type_id, type_name
            FROM employment_types
            WHERE is_active = TRUE OR employment_type_id = ?
            ORDER BY type_name
            """, currentId);
    }

    private List<ReferenceOption> findReferenceOptions(String sql, int currentId)
            throws SQLException {
        List<ReferenceOption> options = new ArrayList<>();

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, currentId);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    options.add(new ReferenceOption(rs.getInt(1), rs.getString(2)));
                }
            }
        }

        return options;
    }

    public boolean updateEmployee(EmployeeDTO employee) throws SQLException {
        String sql = """
            UPDATE employees
            SET name = ?, phone = ?, email = ?, hire_date = ?,
                contract_start = ?, contract_end = ?, dept_id = ?,
                position_id = ?, employment_type_id = ?
            WHERE employee_id = ? AND status <> 'RESIGNED'
            """;

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, employee.getName());
            ps.setString(2, employee.getPhone());
            ps.setString(3, employee.getEmail());
            ps.setObject(4, employee.getHireDate(), java.sql.Types.DATE);
            ps.setObject(5, employee.getContractStart(), java.sql.Types.DATE);
            ps.setObject(6, employee.getContractEnd(), java.sql.Types.DATE);
            ps.setInt(7, employee.getDeptId());
            ps.setInt(8, employee.getPositionId());
            ps.setInt(9, employee.getEmploymentTypeId());
            ps.setInt(10, employee.getEmployeeId());

            return ps.executeUpdate() > 0;
        }
    }
}
