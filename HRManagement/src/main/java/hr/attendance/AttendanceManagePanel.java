package hr.attendance;

import hr.common.ComboItem;
import hr.common.ScreenPanel;
import hr.common.Session;
import hr.dao.ScreenDAO;
import hr.db.DBConnection;

import javax.swing.*;
import java.awt.*;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLIntegrityConstraintViolationException;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * ADM-11 근태 기록 관리.
 * 전 직원 근태 조회·수정, 월 근무 배정 생성, 결근 처리, 누락 기록 추가.
 * 해당 직원·월의 급여가 CONFIRMED/PAID 이면 그 월 근태는 수정할 수 없다(급여 확정 = 근태 마감).
 */
public class AttendanceManagePanel extends ScreenPanel {

    private static final String[] STATUSES = {"SCHEDULED", "NORMAL", "LATE", "EARLY_LEAVE", "ABSENT", "LEAVE"};
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    // 조회 결과의 숨은 열 위치 (표에는 앞 12개 열만 보인다)
    private static final int ID = 12, EMP = 13, SCHEDULE = 14, IN = 15, OUT = 16, DATE = 17, LOCKED = 18, BREAK = 19;

    private final JTextField from = new JTextField(9);
    private final JTextField to = new JTextField(9);
    private final JComboBox<ComboItem> dept = new JComboBox<>();
    private final JComboBox<ComboItem> empFilter = new JComboBox<>();
    private final JComboBox<String> statusFilter = new JComboBox<>();
    private final JTable list = table("근무일", "사번", "이름", "근무표", "출근", "퇴근", "휴게", "근무(분)", "연장", "야간", "상태", "수정자");

    private final JComboBox<ComboItem> employee = new JComboBox<>();
    private final JTextField workDate = new JTextField(9);
    private final JComboBox<ComboItem> schedule = new JComboBox<>();
    private final JTextField clockIn = new JTextField(12);
    private final JTextField clockOut = new JTextField(12);
    private final JSpinner breakMinutes = new JSpinner(new SpinnerNumberModel(60, 0, 600, 10));
    private final JComboBox<String> status = new JComboBox<>(STATUSES);
    private final JLabel calc = new JLabel("근무 - / 연장 - / 야간 -");
    private final JLabel mode = new JLabel("신규 기록");
    private final JButton save = new JButton("저장");
    private final JLabel total = new JLabel(" ");

    // 근무표 id → {시작, 종료, 기본 휴게}
    private final Map<Integer, Object[]> schedules = new HashMap<>();
    private List<Object[]> rows = List.of();
    private Object[] selected;

    public AttendanceManagePanel() {
        super("근태 기록 관리");

        YearMonth now = YearMonth.now();
        from.setText(now.atDay(1).toString());
        to.setText(now.atEndOfMonth().toString());
        statusFilter.addItem("전체");
        for (String s : STATUSES) statusFilter.addItem(s);

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(new JLabel("기간"));
        top.add(from);
        top.add(new JLabel("~"));
        top.add(to);
        top.add(new JLabel("부서"));
        top.add(dept);
        top.add(new JLabel("직원"));
        top.add(empFilter);
        top.add(new JLabel("상태"));
        top.add(statusFilter);
        JButton find = new JButton("조회");
        top.add(find);

        JPanel form = new JPanel(new FlowLayout(FlowLayout.LEFT));
        form.setBorder(BorderFactory.createTitledBorder("선택 기록 수정 / 신규 기록 추가"));
        form.add(mode);
        form.add(new JLabel("직원"));
        form.add(employee);
        form.add(new JLabel("근무일"));
        form.add(workDate);
        form.add(new JLabel("근무표"));
        form.add(schedule);
        form.add(new JLabel("출근"));
        form.add(clockIn);
        form.add(new JLabel("퇴근"));
        form.add(clockOut);
        form.add(new JLabel("휴게"));
        form.add(breakMinutes);
        form.add(new JLabel("상태"));
        form.add(status);
        JButton recalc = new JButton("재계산");
        form.add(recalc);
        form.add(save);
        form.add(calc);

        JButton clear = new JButton("신규");
        JButton assign = new JButton("월 근무 배정 생성");
        JButton absent = new JButton("결근 처리");
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT));
        actions.add(clear);
        actions.add(assign);
        actions.add(absent);
        actions.add(new JLabel("  출퇴근 형식: yyyy-MM-dd HH:mm · 급여 확정(CONFIRMED/PAID) 월은 수정 불가"));

        JPanel south = new JPanel(new BorderLayout());
        south.add(form, BorderLayout.NORTH);
        south.add(actions, BorderLayout.CENTER);
        south.add(total, BorderLayout.SOUTH);

        body.add(top, BorderLayout.NORTH);
        body.add(new JScrollPane(list));
        body.add(south, BorderLayout.SOUTH);

        find.addActionListener(e -> act(this::search));
        recalc.addActionListener(e -> act(this::recalculate));
        save.addActionListener(e -> act(this::saveRecord));
        clear.addActionListener(e -> clearForm());
        assign.addActionListener(e -> act(this::assignMonth));
        absent.addActionListener(e -> act(this::markAbsent));

        list.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && list.getSelectedRow() >= 0) select(rows.get(list.getSelectedRow()));
        });

        clearForm();
    }

    @Override
    public void refresh() throws Exception {
        ComboItem.fill(dept, "전체", ScreenDAO.query(
                "SELECT dept_id, dept_name FROM departments WHERE is_active=TRUE ORDER BY dept_name"));
        List<Object[]> employees = ScreenDAO.query(
                "SELECT employee_id, CONCAT(employee_no,' ',name) FROM employees ORDER BY employee_no");
        ComboItem.fill(empFilter, "전체", employees);
        ComboItem.fill(employee, null, employees);

        schedules.clear();
        List<Object[]> s = ScreenDAO.query(
                "SELECT schedule_id, CONCAT(schedule_name,' ',TIME_FORMAT(start_time,'%H:%i'),'~',TIME_FORMAT(end_time,'%H:%i')), "
                        + "start_time, end_time, break_minutes FROM work_schedules ORDER BY schedule_id");
        for (Object[] r : s) schedules.put(((Number) r[0]).intValue(), new Object[]{r[2], r[3], r[4]});
        ComboItem.fill(schedule, null, s);

        search();
    }

    private void search() throws Exception {
        LocalDate f = date(from, "조회 시작일"), t = date(to, "조회 종료일");
        if (f == null || t == null) throw new IllegalArgumentException("조회 기간을 입력하세요.");

        int d = ComboItem.selectedId(dept), e = ComboItem.selectedId(empFilter);
        String st = statusFilter.getSelectedIndex() == 0 ? "" : (String) statusFilter.getSelectedItem();

        rows = ScreenDAO.query(
                "SELECT DATE_FORMAT(a.work_date,'%Y-%m-%d'), e.employee_no, e.name, ws.schedule_name, "
                        + "DATE_FORMAT(a.clock_in,'%m-%d %H:%i'), DATE_FORMAT(a.clock_out,'%m-%d %H:%i'), "
                        + "a.break_minutes, a.work_minutes, a.overtime_minutes, a.night_minutes, a.status, ed.name, "
                        + "a.attendance_id, a.employee_id, a.schedule_id, "
                        + "DATE_FORMAT(a.clock_in,'%Y-%m-%d %H:%i'), DATE_FORMAT(a.clock_out,'%Y-%m-%d %H:%i'), "
                        + "DATE_FORMAT(a.work_date,'%Y-%m-%d'), "
                        + "(SELECT COUNT(*) FROM payroll p WHERE p.employee_id=a.employee_id "
                        + " AND p.pay_year_month=DATE_FORMAT(a.work_date,'%Y-%m') AND p.status<>'DRAFT'), "
                        + "a.break_minutes "
                        + "FROM attendance a "
                        + "JOIN employees e ON a.employee_id=e.employee_id "
                        + "JOIN work_schedules ws ON a.schedule_id=ws.schedule_id "
                        + "LEFT JOIN employees ed ON a.edited_by=ed.employee_id "
                        + "WHERE a.work_date BETWEEN ? AND ? AND (?=0 OR e.dept_id=?) AND (?=0 OR a.employee_id=?) "
                        + "AND (?='' OR a.status=?) ORDER BY a.work_date DESC, e.employee_no",
                f, t, d, d, e, e, st, st);
        fill(list, rows);

        long work = 0, overtime = 0, night = 0;
        for (Object[] r : rows) {
            work += r[7] == null ? 0 : ((Number) r[7]).longValue();
            overtime += r[8] == null ? 0 : ((Number) r[8]).longValue();
            night += r[9] == null ? 0 : ((Number) r[9]).longValue();
        }
        total.setText(String.format("합계: %d건 · 총 근무 %,d분 / 연장 %,d분 / 야간 %,d분", rows.size(), work, overtime, night));
        clearForm();
    }

    private void select(Object[] row) {
        selected = row;
        mode.setText("[수정] ");
        ComboItem.select(employee, ((Number) row[EMP]).intValue());
        employee.setEnabled(false);
        workDate.setText((String) row[DATE]);
        workDate.setEditable(false);
        ComboItem.select(schedule, ((Number) row[SCHEDULE]).intValue());
        clockIn.setText(row[IN] == null ? "" : (String) row[IN]);
        clockOut.setText(row[OUT] == null ? "" : (String) row[OUT]);
        breakMinutes.setValue(row[BREAK] == null ? 0 : ((Number) row[BREAK]).intValue());
        status.setSelectedItem(row[10]);
        calc.setText("근무 " + text(row[7]) + " / 연장 " + text(row[8]) + " / 야간 " + text(row[9]));

        boolean locked = ((Number) row[LOCKED]).intValue() > 0;
        save.setEnabled(!locked);
        message.setText(locked ? "해당 월 급여가 확정되어 수정할 수 없습니다." : " ");
    }

    private void clearForm() {
        selected = null;
        list.clearSelection();
        mode.setText("[신규] ");
        employee.setEnabled(true);
        workDate.setText(LocalDate.now().toString());
        workDate.setEditable(true);
        clockIn.setText("");
        clockOut.setText("");
        breakMinutes.setValue(60);
        status.setSelectedItem("NORMAL");
        calc.setText("근무 - / 연장 - / 야간 -");
        save.setEnabled(true);
    }

    /** 폼 값 검증 + 근무/연장/야간 계산. 계산할 수 없으면(출근 없음) 분 값은 null. */
    private record Form(int employeeId, LocalDate date, int scheduleId, LocalDateTime in, LocalDateTime out,
                        int breakMinutes, AttendanceCalculator.Result result, String computedStatus) {
    }

    private Form form() {
        if (!(employee.getSelectedItem() instanceof ComboItem emp)) throw new IllegalArgumentException("직원을 선택하세요.");
        if (!(schedule.getSelectedItem() instanceof ComboItem sc)) throw new IllegalArgumentException("근무표를 선택하세요.");
        LocalDate d = date(workDate, "근무일");
        if (d == null) throw new IllegalArgumentException("근무일을 입력하세요.");

        LocalDateTime in = dateTime(clockIn, "출근"), out = dateTime(clockOut, "퇴근");
        int brk = (Integer) breakMinutes.getValue();
        if (in == null && out != null) throw new IllegalArgumentException("출근 없이 퇴근만 입력할 수 없습니다.");
        if (in == null) return new Form(emp.id(), d, sc.id(), null, null, brk, null, null);

        Object[] s = schedules.get(sc.id());
        LocalTime start = LocalTime.parse(s[0].toString()), end = LocalTime.parse(s[1].toString());
        if (out == null) return new Form(emp.id(), d, sc.id(), in, null, brk, null,
                AttendanceCalculator.clockInStatus(d, in, start));

        if (out.isBefore(in)) throw new IllegalArgumentException("퇴근은 출근 이후여야 합니다.");
        AttendanceCalculator.Result r = AttendanceCalculator.calculate(d, in, out, brk, start, end,
                ((Number) s[2]).intValue());
        return new Form(emp.id(), d, sc.id(), in, out, brk, r, r.status());
    }

    private LocalDateTime dateTime(JTextField field, String label) {
        String s = field.getText().trim();
        if (s.isEmpty()) return null;
        try {
            return LocalDateTime.parse(s, DATE_TIME);
        } catch (DateTimeException e) {
            throw new IllegalArgumentException(label + "은(는) yyyy-MM-dd HH:mm 형식으로 입력하세요.");
        }
    }

    private void recalculate() {
        Form f = form();
        if (f.computedStatus() != null) status.setSelectedItem(f.computedStatus());
        calc.setText(f.result() == null ? "근무 - / 연장 - / 야간 -"
                : "근무 " + f.result().workMinutes() + " / 연장 " + f.result().overtimeMinutes()
                + " / 야간 " + f.result().nightMinutes());
    }

    private boolean locked(int employeeId, LocalDate d) throws Exception {
        return ((Number) ScreenDAO.query(
                "SELECT COUNT(*) FROM payroll WHERE employee_id=? AND pay_year_month=? AND status<>'DRAFT'",
                employeeId, YearMonth.from(d).toString()).get(0)[0]).intValue() > 0;
    }

    private void saveRecord() throws Exception {
        Form f = form();
        if (locked(f.employeeId(), f.date()))
            throw new IllegalArgumentException("급여가 확정된 월의 근태는 수정할 수 없습니다.");

        Integer work = f.result() == null ? null : f.result().workMinutes();
        Integer overtime = f.result() == null ? null : f.result().overtimeMinutes();
        Integer night = f.result() == null ? null : f.result().nightMinutes();
        // 관리자가 고른 상태를 저장한다(재계산 버튼을 누르면 계산된 상태로 바뀐다)
        String st = (String) status.getSelectedItem();

        if (selected != null) {
            ScreenDAO.update(
                    "UPDATE attendance SET schedule_id=?, clock_in=?, clock_out=?, break_minutes=?, work_minutes=?, "
                            + "overtime_minutes=?, night_minutes=?, status=?, edited_by=? WHERE attendance_id=?",
                    f.scheduleId(), f.in(), f.out(), f.breakMinutes(), work, overtime, night, st,
                    Session.employeeId, selected[ID]);
            search();
            message.setText("근태 기록을 수정했습니다.");
            return;
        }

        try {
            ScreenDAO.update(
                    "INSERT INTO attendance(employee_id,schedule_id,work_date,clock_in,clock_out,break_minutes,"
                            + "work_minutes,overtime_minutes,night_minutes,status,edited_by) VALUES(?,?,?,?,?,?,?,?,?,?,?)",
                    f.employeeId(), f.scheduleId(), f.date(), f.in(), f.out(), f.breakMinutes(),
                    work, overtime, night, st, Session.employeeId);
        } catch (SQLIntegrityConstraintViolationException e) {
            throw new IllegalArgumentException("해당 직원의 그 날짜 근태가 이미 있습니다. 목록에서 선택해 수정하세요.");
        }
        search();
        message.setText("근태 기록을 추가했습니다.");
    }

    /** 재직 직원 × 해당 월 평일마다 SCHEDULED 행 생성 (이미 있거나 급여 확정된 직원은 건너뜀) */
    private void assignMonth() throws Exception {
        JTextField month = new JTextField(YearMonth.now().toString());
        JComboBox<ComboItem> sc = new JComboBox<>();
        for (int i = 0; i < schedule.getItemCount(); i++) sc.addItem(schedule.getItemAt(i));

        if (JOptionPane.showConfirmDialog(this, new Object[]{"대상 월 (yyyy-MM)", month, "근무표", sc},
                "월 근무 배정 생성", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        if (!(sc.getSelectedItem() instanceof ComboItem chosen)) throw new IllegalArgumentException("근무표를 선택하세요.");

        YearMonth m;
        try {
            m = YearMonth.parse(month.getText().trim());
        } catch (DateTimeException e) {
            throw new IllegalArgumentException("대상 월은 yyyy-MM 형식으로 입력하세요.");
        }
        int brk = ((Number) schedules.get(chosen.id())[2]).intValue();

        int created = 0;
        try (Connection c = DBConnection.getConnection();
             PreparedStatement p = c.prepareStatement(
                     "INSERT INTO attendance(employee_id,schedule_id,work_date,break_minutes,status) "
                             + "SELECT e.employee_id, ?, ?, ?, 'SCHEDULED' FROM employees e "
                             + "WHERE e.status='ACTIVE' AND e.hire_date<=? "
                             + "AND NOT EXISTS (SELECT 1 FROM attendance x WHERE x.employee_id=e.employee_id AND x.work_date=?) "
                             + "AND NOT EXISTS (SELECT 1 FROM payroll p WHERE p.employee_id=e.employee_id "
                             + " AND p.pay_year_month=? AND p.status<>'DRAFT')")) {
            for (LocalDate d = m.atDay(1); !d.isAfter(m.atEndOfMonth()); d = d.plusDays(1)) {
                if (d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY) continue;
                p.setInt(1, chosen.id());
                p.setObject(2, d);
                p.setInt(3, brk);
                p.setObject(4, d);
                p.setObject(5, d);
                p.setString(6, m.toString());
                p.addBatch();
            }
            for (int n : p.executeBatch()) created += Math.max(n, 0);
        }

        search();
        message.setText(m + " 근무 배정 " + created + "건을 생성했습니다.");
    }

    /** 조회 기간 중 지난 날짜의 미출근 SCHEDULED 를 ABSENT 로 */
    private void markAbsent() throws Exception {
        LocalDate f = date(from, "조회 시작일"), t = date(to, "조회 종료일");
        if (f == null || t == null) throw new IllegalArgumentException("조회 기간을 입력하세요.");

        if (JOptionPane.showConfirmDialog(this,
                f + " ~ " + t + " 중 오늘 이전의 출근 기록 없는 배정(SCHEDULED)을 결근(ABSENT)으로 바꿀까요?",
                "결근 처리", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;

        int n = ScreenDAO.update(
                "UPDATE attendance a SET a.status='ABSENT', a.edited_by=? "
                        + "WHERE a.status='SCHEDULED' AND a.clock_in IS NULL AND a.work_date BETWEEN ? AND ? "
                        + "AND a.work_date<CURDATE() "
                        + "AND NOT EXISTS (SELECT 1 FROM payroll p WHERE p.employee_id=a.employee_id "
                        + " AND p.pay_year_month=DATE_FORMAT(a.work_date,'%Y-%m') AND p.status<>'DRAFT')",
                Session.employeeId, f, t);

        search();
        message.setText("결근 처리 " + n + "건");
    }
}
