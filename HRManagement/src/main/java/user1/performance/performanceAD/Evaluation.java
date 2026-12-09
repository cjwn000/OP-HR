package user1.performance.performanceAD;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;

/**
 * 인사평가 한 건 (performance 테이블 한 행 + 직원·부서·평가자 이름).
 * 관리자 DAO(PerformanceAdminDAO)와 사용자 DAO(MyEvaluationDAO)가 같이 쓰는 데이터 클래스.
 */
public class Evaluation {

    public int evaluationId;
    public int employeeId;
    public String employeeNo;
    public String employeeName;
    public Integer deptId;
    public String deptName;
    public Integer evaluatorId;
    public String evaluatorName;
    public String period;
    public int score;
    public String comment;
    public LocalDateTime createdAt;

    /** 두 DAO 가 같이 쓰는 조회 SQL (WHERE 앞까지) */
    static final String BASE_SELECT = """
            SELECT p.evaluation_id, p.employee_id, e.employee_no, e.name, e.dept_id, d.dept_name,
                   p.evaluator_id, ev.name AS evaluator_name, p.evaluation_period, p.score,
                   p.comment, p.created_at
              FROM performance p
              JOIN employees e ON e.employee_id = p.employee_id
              LEFT JOIN departments d ON d.dept_id = e.dept_id
              LEFT JOIN employees ev ON ev.employee_id = p.evaluator_id
            """;

    public String grade() {
        return grade(score);
    }

    /** 점수 → 등급 (S 90 이상, A 80, B 70, C 60, D 그 미만) */
    public static String grade(int score) {
        if (score >= 90) return "S";
        if (score >= 80) return "A";
        if (score >= 70) return "B";
        if (score >= 60) return "C";
        return "D";
    }

    /** ResultSet 현재 행 → Evaluation */
    static Evaluation from(ResultSet rs) throws SQLException {
        Evaluation v = new Evaluation();
        v.evaluationId = rs.getInt("evaluation_id");
        v.employeeId = rs.getInt("employee_id");
        v.employeeNo = rs.getString("employee_no");
        v.employeeName = rs.getString("name");
        v.deptId = (Integer) rs.getObject("dept_id");
        v.deptName = rs.getString("dept_name");
        v.evaluatorId = (Integer) rs.getObject("evaluator_id");
        v.evaluatorName = rs.getString("evaluator_name");
        v.period = rs.getString("evaluation_period");
        v.score = rs.getInt("score");
        v.comment = rs.getString("comment");
        Timestamp c = rs.getTimestamp("created_at");
        v.createdAt = c == null ? null : c.toLocalDateTime();
        return v;
    }
}
