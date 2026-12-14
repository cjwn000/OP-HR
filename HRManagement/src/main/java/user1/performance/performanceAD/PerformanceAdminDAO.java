package user1.performance.performanceAD;

import hr.common.Session;
import hr.db.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * [관리자] ADM-17 인사평가 관리 DAO.
 * 평가 등록·조회·수정·삭제와 부서·직원·기간 콤보 목록.
 * 모든 메서드가 DAO 안에서 관리자 권한(Session.role = 'ADMIN')을 다시 확인한다.
 */
public class PerformanceAdminDAO {

    public static final int SCORE_MIN = 0;
    public static final int SCORE_MAX = 100;
    public static final int COMMENT_MAX = 500;

    // ------------------------------------------------------------------ 콤보박스용 DTO

    /** 부서 */
    public static class Dept {
        public final int deptId;
        public final String deptName;

        public Dept(int deptId, String deptName) {
            this.deptId = deptId;
            this.deptName = deptName;
        }

        @Override
        public String toString() {
            return deptName;
        }
    }

    /** 직원 */
    public static class EmployeeItem {
        public final int employeeId;
        public final String employeeNo;
        public final String name;
        public final String deptName;

        public EmployeeItem(int employeeId, String employeeNo, String name, String deptName) {
            this.employeeId = employeeId;
            this.employeeNo = employeeNo;
            this.name = name;
            this.deptName = deptName;
        }

        @Override
        public String toString() {
            return name + " (" + employeeNo + ", " + deptName + ")";
        }
    }

    // ------------------------------------------------------------------ 기준값

    /** 활성 부서 목록 */
    public List<Dept> findDepartments() throws SQLException {
        requireAdmin();
        List<Dept> list = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(
                     "SELECT dept_id, dept_name FROM departments WHERE is_active = TRUE ORDER BY dept_name");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) list.add(new Dept(rs.getInt(1), rs.getString(2)));
        }
        return list;
    }

    /** 재직 직원 목록 (deptId null = 전체 부서) */
    public List<EmployeeItem> findEmployees(Integer deptId) throws SQLException {
        requireAdmin();
        String sql = """
                SELECT e.employee_id, e.employee_no, e.name, d.dept_name
                  FROM employees e JOIN departments d ON d.dept_id = e.dept_id
                 WHERE e.status = 'ACTIVE'
                """ + (deptId == null ? "" : " AND e.dept_id = ?") + " ORDER BY d.dept_name, e.name";
        List<EmployeeItem> list = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            if (deptId != null) ps.setInt(1, deptId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new EmployeeItem(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getString(4)));
                }
            }
        }
        return list;
    }

    /** 등록된 평가 기간 목록 (최근 순) */
    public List<String> findPeriods() throws SQLException {
        requireAdmin();
        List<String> list = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(
                     "SELECT DISTINCT evaluation_period FROM performance ORDER BY evaluation_period DESC");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) list.add(rs.getString(1));
        }
        return list;
    }

    // ------------------------------------------------------------------ CRUD

    /**
     * 평가 목록 조회.
     * @param deptId  부서 (null = 전체)
     * @param period  평가 기간 (null = 전체)
     * @param keyword 이름 또는 사번 일부 (null/빈값 = 전체)
     */
    public List<Evaluation> findAll(Integer deptId, String period, String keyword) throws SQLException {
        requireAdmin();
        StringBuilder sql = new StringBuilder(Evaluation.BASE_SELECT).append(" WHERE 1 = 1");
        if (deptId != null) sql.append(" AND e.dept_id = ?");
        if (period != null) sql.append(" AND p.evaluation_period = ?");
        boolean hasKeyword = keyword != null && !keyword.isBlank();
        if (hasKeyword) sql.append(" AND (e.name LIKE ? OR e.employee_no LIKE ?)");
        sql.append(" ORDER BY p.evaluation_period DESC, d.dept_name, e.name");

        List<Evaluation> list = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql.toString())) {
            int i = 1;
            if (deptId != null) ps.setInt(i++, deptId);
            if (period != null) ps.setString(i++, period);
            if (hasKeyword) {
                String like = "%" + keyword.trim() + "%";
                ps.setString(i++, like);
                ps.setString(i, like);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(Evaluation.from(rs));
            }
        }
        return list;
    }

    /** 평가 등록. 같은 직원·같은 기간은 1건만 (UNIQUE(employee_id, evaluation_period)) */
    public void insert(int employeeId, String period, int score, String comment) throws SQLException {
        requireAdmin();
        validate(period, score, comment);
        String sql = """
                INSERT INTO performance (employee_id, evaluator_id, evaluation_period, score, comment, created_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """;
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, employeeId);
            setEvaluator(ps, 2);
            ps.setString(3, period.trim());
            ps.setInt(4, score);
            ps.setString(5, comment == null ? null : comment.trim());
            ps.setTimestamp(6, Timestamp.valueOf(LocalDateTime.now().withNano(0)));
            ps.executeUpdate();
        } catch (SQLIntegrityConstraintViolationException dup) {
            throw new IllegalStateException("이 직원은 '" + period.trim() + "' 평가가 이미 등록되어 있습니다. 수정을 이용하세요.");
        }
    }

    /** 평가 수정 (기간·점수·코멘트). 평가자는 수정한 관리자로 바뀐다. */
    public void update(int evaluationId, String period, int score, String comment) throws SQLException {
        requireAdmin();
        validate(period, score, comment);
        String sql = """
                UPDATE performance SET evaluation_period = ?, score = ?, comment = ?, evaluator_id = ?
                 WHERE evaluation_id = ?
                """;
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, period.trim());
            ps.setInt(2, score);
            ps.setString(3, comment == null ? null : comment.trim());
            setEvaluator(ps, 4);
            ps.setInt(5, evaluationId);
            if (ps.executeUpdate() == 0) throw new IllegalStateException("이미 삭제된 평가입니다.");
        } catch (SQLIntegrityConstraintViolationException dup) {
            throw new IllegalStateException("이 직원은 '" + period.trim() + "' 평가가 이미 있습니다.");
        }
    }

    /** 평가 삭제 */
    public void delete(int evaluationId) throws SQLException {
        requireAdmin();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("DELETE FROM performance WHERE evaluation_id = ?")) {
            ps.setInt(1, evaluationId);
            if (ps.executeUpdate() == 0) throw new IllegalStateException("이미 삭제된 평가입니다.");
        }
    }

    // ------------------------------------------------------------------ 공통

    /** 오늘 기준 기본 평가 기간: 1~6월 → yyyy-H1, 7~12월 → yyyy-H2 */
    public static String currentPeriod() {
        LocalDate d = LocalDate.now();
        return d.getYear() + (d.getMonthValue() <= 6 ? "-H1" : "-H2");
    }

    private void validate(String period, int score, String comment) {
        if (period == null || period.isBlank()) throw new IllegalArgumentException("평가 기간을 입력하세요. (예: 2026-H2)");
        if (period.trim().length() > 20) throw new IllegalArgumentException("평가 기간은 20자 이내로 입력하세요.");
        if (score < SCORE_MIN || score > SCORE_MAX) throw new IllegalArgumentException("점수는 0~100 사이여야 합니다.");
        if (comment != null && comment.trim().length() > COMMENT_MAX) {
            throw new IllegalArgumentException("코멘트는 " + COMMENT_MAX + "자 이내로 입력하세요.");
        }
    }

    /** evaluator_id = 로그인한 관리자의 employee_id (직원과 연결 안 된 관리자 계정이면 NULL) */
    private void setEvaluator(PreparedStatement ps, int index) throws SQLException {
        int evaluator = Session.employeeId;
        if (evaluator > 0) ps.setInt(index, evaluator);
        else ps.setNull(index, Types.INTEGER);
    }

    private void requireAdmin() {
        if (Session.role == null || !"ADMIN".equals(Session.role)) {
            throw new SecurityException("관리자만 사용할 수 있는 기능입니다.");
        }
    }
}
