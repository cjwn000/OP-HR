package user1.performance;

import hr.common.Session;
import hr.db.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * [사용자] USR-08 평가 결과 DAO.
 * 로그인한 본인의 평가만 조회한다 (employee_id 는 Session 에서 꺼냄). 등록·수정·삭제 없음.
 */
public class MyEvaluationDAO {

    /** 본인 평가 결과 (최근 기간 순) */
    public List<Evaluation> findMine() throws SQLException {
        if (Session.role == null) throw new SecurityException("로그인이 필요합니다.");

        String sql = Evaluation.BASE_SELECT
                + " WHERE p.employee_id = ? ORDER BY p.evaluation_period DESC, p.created_at DESC";
        List<Evaluation> list = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, Session.employeeId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(Evaluation.from(rs));
            }
        }
        return list;
    }
}
