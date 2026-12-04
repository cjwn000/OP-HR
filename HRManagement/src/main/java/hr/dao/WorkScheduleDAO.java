package hr.dao;

import hr.db.DBConnection;
import hr.dto.WorkScheduleDTO;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/** 근무표 정보의 조회, 등록, 수정 및 활성 상태 변경을 처리한다. */
public class WorkScheduleDAO {
    public List<WorkScheduleDTO> findAll(String keyword) throws SQLException {
        String sql = """
                SELECT schedule_id, schedule_name, start_time, end_time, break_minutes,
                       effective_from, effective_to, is_active,
                       (SELECT COUNT(*) FROM attendance r WHERE r.schedule_id=t.schedule_id) AS usage_count
                FROM work_schedules t
                WHERE schedule_name LIKE ?
                ORDER BY is_active DESC, schedule_id DESC
                """;
        List<WorkScheduleDTO> result = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, "%" + (keyword == null ? "" : keyword.strip()) + "%");
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Date end = rs.getDate("effective_to");
                    result.add(new WorkScheduleDTO(rs.getInt("schedule_id"),
                            rs.getString("schedule_name"), rs.getTime("start_time").toLocalTime(),
                            rs.getTime("end_time").toLocalTime(), rs.getInt("break_minutes"),
                            rs.getDate("effective_from").toLocalDate(),
                            end == null ? null : end.toLocalDate(), rs.getBoolean("is_active"), rs.getLong("usage_count")));
                }
            }
        }
        return result;
    }

    public void save(WorkScheduleDTO item) throws SQLException {
        boolean insert = item.id() == 0;
        String sql = insert ? """
                INSERT INTO work_schedules
                    (schedule_name, start_time, end_time, break_minutes, effective_from, effective_to)
                VALUES (?, ?, ?, ?, ?, ?)
                """ : """
                UPDATE work_schedules
                SET schedule_name=?, start_time=?, end_time=?, break_minutes=?,
                    effective_from=?, effective_to=?
                WHERE schedule_id=?
                """;
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, item.name());
            ps.setTime(2, Time.valueOf(item.start()));
            ps.setTime(3, Time.valueOf(item.end()));
            ps.setInt(4, item.breakMinutes());
            ps.setDate(5, Date.valueOf(item.effectiveFrom()));
            if (item.effectiveTo() == null) ps.setNull(6, Types.DATE);
            else ps.setDate(6, Date.valueOf(item.effectiveTo()));
            if (!insert) ps.setInt(7, item.id());
            ps.executeUpdate();
        }
    }

    public void setActive(int id, boolean active) throws SQLException {
        String sql = "UPDATE work_schedules SET is_active=? WHERE schedule_id=?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBoolean(1, active);
            ps.setInt(2, id);
            ps.executeUpdate();
        }
    }
    /** 월별 직원 근무표 배정 내역을 조회한다. */
    public List<hr.dto.MonthlyScheduleDTO> findMonth(java.time.YearMonth month, String keyword) throws SQLException {
        String sql = """
                SELECT e.employee_id, e.employee_no, e.name, a.work_date, w.schedule_name, a.status
                FROM employees e LEFT JOIN attendance a ON a.employee_id=e.employee_id AND a.work_date BETWEEN ? AND ?
                LEFT JOIN work_schedules w ON w.schedule_id=a.schedule_id
                WHERE (e.status <> 'RESIGNED' OR a.attendance_id IS NOT NULL)
                  AND (e.name LIKE ? OR e.employee_no LIKE ?)
                ORDER BY e.employee_no, a.work_date
                """;
        List<hr.dto.MonthlyScheduleDTO> result = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setDate(1, Date.valueOf(month.atDay(1))); ps.setDate(2, Date.valueOf(month.atEndOfMonth()));
            ps.setString(3, "%" + keyword.strip() + "%");
            ps.setString(4, "%" + keyword.strip() + "%");
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Date day = rs.getDate(4);
                    result.add(new hr.dto.MonthlyScheduleDTO(rs.getInt(1), rs.getString(2), rs.getString(3), day == null ? null : day.toLocalDate(), rs.getString(5), rs.getString(6)));
                }
            }
        }
        return result;
    }

    /** 선택한 날짜에 근무표를 배정한다. 기존 근태 기록은 덮어쓰지 않는다. */
    public void assign(int employeeId, int scheduleId, java.time.LocalDate day) throws SQLException {
        String sql = """
                INSERT INTO attendance(employee_id, schedule_id, work_date, break_minutes, status)
                SELECT ?, schedule_id, ?, break_minutes, 'SCHEDULED' FROM work_schedules
                WHERE schedule_id=? AND is_active=TRUE AND effective_from<=? AND (effective_to IS NULL OR effective_to>=?)
                """;
        try (Connection conn = DBConnection.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, employeeId); ps.setDate(2, Date.valueOf(day)); ps.setInt(3, scheduleId);
            ps.setDate(4, Date.valueOf(day)); ps.setDate(5, Date.valueOf(day));
            if (ps.executeUpdate() == 0) throw new IllegalArgumentException("해당 날짜에 적용 가능한 근무표가 아닙니다.");
        }
    }

    /** 출퇴근 기록이 없는 예정 근무 배정만 삭제한다. */
    public void deleteAssignment(int employeeId, java.time.LocalDate day) throws SQLException {
        String sql = """
                DELETE FROM attendance
                WHERE employee_id=? AND work_date=? AND status='SCHEDULED'
                  AND clock_in IS NULL AND clock_out IS NULL
                """;
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, employeeId);
            ps.setDate(2, Date.valueOf(day));
            if (ps.executeUpdate() == 0)
                throw new IllegalArgumentException("출퇴근 또는 휴가 기록이 있거나 삭제할 배정이 없습니다.");
        }
    }

    /** 근태 기록에서 참조하지 않는 근무유형만 삭제한다. */
    public void deleteType(int scheduleId) throws SQLException {
        String sql = """
                DELETE FROM work_schedules
                WHERE schedule_id=? AND NOT EXISTS (
                    SELECT 1 FROM attendance WHERE schedule_id=?
                )
                """;
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, scheduleId);
            ps.setInt(2, scheduleId);
            if (ps.executeUpdate() == 0)
                throw new IllegalArgumentException("참조 근태 기록이 있거나 이미 삭제된 근무유형입니다.");
        }
    }
}
