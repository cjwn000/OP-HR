package hr.payroll;

import hr.common.ComboItem;
import hr.common.ScreenPanel;
import hr.dao.ScreenDAO;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

/**
 * ADM-15 급여 산정·확정.
 * 선택한 급여연월의 급여를 계산(DRAFT) → 검토 → 확정(CONFIRMED) → 지급(PAID) 처리한다.
 * 확정 이후에는 재계산할 수 없고, 해당 월 근태 수정도 잠긴다.
 */
public class PayrollPanel extends ScreenPanel {

    // 조회 결과의 숨은 열 위치
    private static final int STATUS = 7, PAYROLL_ID = 9, EMPLOYEE_ID = 10;

    private final JComboBox<String> month = new JComboBox<>();
    private final JComboBox<ComboItem> dept = new JComboBox<>();
    private final JTable list = table("사번", "이름", "부서", "기본급", "수당합계", "공제합계", "실지급액", "상태", "확정일시");
    private final JLabel summary = new JLabel(" ");
    private final JProgressBar progress = new JProgressBar();
    private final List<JButton> buttons = new ArrayList<>();

    private List<Object[]> rows = List.of();

    public PayrollPanel() {
        super("급여 산정·확정");

        YearMonth now = YearMonth.now();
        for (int i = 0; i < 12; i++) month.addItem(now.minusMonths(i).toString());

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(new JLabel("급여 연월"));
        top.add(month);
        top.add(new JLabel("부서"));
        top.add(dept);
        top.add(button("조회", () -> act(this::search)));
        top.add(button("급여 계산(DRAFT)", this::calculateAll));
        top.add(button("선택 확정", () -> act(this::confirmSelected)));
        top.add(button("전체 확정", () -> act(this::confirmAll)));
        top.add(button("지급 처리", () -> act(this::pay)));

        JPanel south = new JPanel(new BorderLayout(8, 4));
        JPanel south1 = new JPanel(new FlowLayout(FlowLayout.LEFT));
        south1.add(button("명세 상세 보기", () -> act(this::openPayslip)));
        south1.add(button("DRAFT 재계산", () -> act(this::recalculateSelected)));
        progress.setStringPainted(true);
        progress.setVisible(false);
        south1.add(progress);
        south.add(summary, BorderLayout.NORTH);
        south.add(south1, BorderLayout.CENTER);
        south.add(new JLabel("CONFIRMED 이후에는 재계산·삭제 불가 · 사용자 급여 명세에는 CONFIRMED/PAID 만 공개"),
                BorderLayout.SOUTH);

        body.add(top, BorderLayout.NORTH);
        body.add(new JScrollPane(list));
        body.add(south, BorderLayout.SOUTH);

        list.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) act(this::showAttendanceSummary);
        });
        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) act(PayrollPanel.this::openPayslip);
            }
        });
    }

    private JButton button(String text, Runnable action) {
        JButton b = new JButton(text);
        b.addActionListener(e -> action.run());
        buttons.add(b);
        return b;
    }

    @Override
    public void refresh() throws Exception {
        ComboItem.fill(dept, "전체", ScreenDAO.query(
                "SELECT dept_id, dept_name FROM departments WHERE is_active=TRUE ORDER BY dept_name"));
        search();
    }

    private YearMonth ym() {
        return YearMonth.parse((String) month.getSelectedItem());
    }

    private void search() throws Exception {
        int d = ComboItem.selectedId(dept);
        rows = ScreenDAO.query(
                "SELECT e.employee_no, e.name, d.dept_name, FORMAT(p.base_amount,0), FORMAT(p.allowance_total,0), "
                        + "FORMAT(p.deduction_total,0), FORMAT(p.net_amount,0), p.status, "
                        + "DATE_FORMAT(p.confirmed_at,'%Y-%m-%d %H:%i'), p.payroll_id, p.employee_id, p.net_amount "
                        + "FROM payroll p JOIN employees e ON p.employee_id=e.employee_id "
                        + "JOIN departments d ON e.dept_id=d.dept_id "
                        + "WHERE p.pay_year_month=? AND (?=0 OR e.dept_id=?) ORDER BY e.employee_no",
                ym().toString(), d, d);
        fill(list, rows);

        double net = rows.stream().mapToDouble(r -> ((Number) r[11]).doubleValue()).sum();
        summary.setText(rows.isEmpty() ? ym() + " 급여가 아직 계산되지 않았습니다. [급여 계산]을 눌러 주세요."
                : String.format("%s · %d명 · 실지급 합계 %,.0f원", ym(), rows.size(), net));
    }

    private Object[] selected() {
        int r = list.getSelectedRow();
        if (r < 0) throw new IllegalArgumentException("직원 급여 행을 선택하세요.");
        return rows.get(r);
    }

    private void showAttendanceSummary() throws Exception {
        int r = list.getSelectedRow();
        if (r < 0) return;
        Object[] row = rows.get(r);
        YearMonth m = ym();

        Object[] a = ScreenDAO.query(
                "SELECT COALESCE(SUM(work_minutes),0), COALESCE(SUM(overtime_minutes),0), COALESCE(SUM(night_minutes),0), "
                        + "COALESCE(SUM(status='ABSENT'),0), "
                        + "(SELECT COALESCE(SUM(lr.used_days),0) FROM leave_requests lr JOIN leave_types lt "
                        + " ON lr.leave_type_id=lt.leave_type_id WHERE lr.employee_id=? AND lr.status='APPROVED' "
                        + " AND lt.paid_flag=FALSE AND lr.start_date BETWEEN ? AND ?) "
                        + "FROM attendance WHERE employee_id=? AND work_date BETWEEN ? AND ?",
                row[EMPLOYEE_ID], m.atDay(1), m.atEndOfMonth(), row[EMPLOYEE_ID], m.atDay(1), m.atEndOfMonth()).get(0);

        summary.setText(String.format("근태 요약 (%s %s, %s): 근무 %,d분 · 연장 %,d분 · 야간 %,d분 · 무급휴가 %s일 · 결근 %s일",
                row[0], row[1], m, ((Number) a[0]).longValue(), ((Number) a[1]).longValue(),
                ((Number) a[2]).longValue(), a[4], a[3]));
    }

    /** 대상 직원 전체 계산. 직원 수만큼 DB 왕복이 있어 SwingWorker 로 돌려 화면이 멈추지 않게 한다. */
    private void calculateAll() {
        YearMonth m = ym();
        int d = ComboItem.selectedId(dept);
        if (JOptionPane.showConfirmDialog(this,
                m + " 급여를 계산(DRAFT)할까요?\n이미 확정(CONFIRMED/PAID)된 직원은 건너뜁니다.",
                "급여 계산", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;

        setBusy(true);
        new SwingWorker<int[], Integer>() {
            @Override
            protected int[] doInBackground() throws Exception {
                List<Integer> targets = PayrollCalculator.targets(m, d);
                int done = 0, skipped = 0;
                for (int i = 0; i < targets.size(); i++) {
                    if (PayrollCalculator.calculate(targets.get(i), m)) done++;
                    else skipped++;
                    setProgress((i + 1) * 100 / targets.size());
                }
                return new int[]{done, skipped};
            }

            @Override
            protected void done() {
                setBusy(false);
                act(() -> {
                    int[] r = get();
                    search();
                    message.setText(m + " 급여 계산 완료: " + r[0] + "명 계산, " + r[1] + "명 확정되어 건너뜀");
                });
            }

            {
                addPropertyChangeListener(e -> {
                    if ("progress".equals(e.getPropertyName())) progress.setValue((Integer) e.getNewValue());
                });
            }
        }.execute();
    }

    private void setBusy(boolean busy) {
        for (JButton b : buttons) b.setEnabled(!busy);
        progress.setValue(0);
        progress.setVisible(busy);
    }

    private void recalculateSelected() throws Exception {
        Object[] row = selected();
        if (!"DRAFT".equals(row[STATUS])) throw new IllegalArgumentException("DRAFT 상태만 재계산할 수 있습니다.");
        if (!PayrollCalculator.calculate(((Number) row[EMPLOYEE_ID]).intValue(), ym()))
            throw new IllegalArgumentException("이미 확정된 급여라 재계산하지 않았습니다.");
        search();
        message.setText(row[1] + " 급여를 다시 계산했습니다.");
    }

    private boolean confirm(String text, String title) {
        return JOptionPane.showConfirmDialog(this, text, title, JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION;
    }

    private void confirmSelected() throws Exception {
        Object[] row = selected();
        if (!"DRAFT".equals(row[STATUS])) throw new IllegalArgumentException("DRAFT 상태만 확정할 수 있습니다.");
        if (!confirm(row[1] + " 직원의 " + ym() + " 급여를 확정할까요?\n확정 후에는 재계산과 해당 월 근태 수정이 잠깁니다.", "급여 확정"))
            return;
        ScreenDAO.update("UPDATE payroll SET status='CONFIRMED', confirmed_at=NOW() WHERE payroll_id=? AND status='DRAFT'",
                row[PAYROLL_ID]);
        search();
        message.setText("확정했습니다.");
    }

    private void confirmAll() throws Exception {
        if (!confirm(ym() + " 의 DRAFT 급여를 전부(전체 부서) 확정할까요?\n확정 후에는 재계산과 해당 월 근태 수정이 잠깁니다.", "전체 확정"))
            return;
        int n = ScreenDAO.update(
                "UPDATE payroll SET status='CONFIRMED', confirmed_at=NOW() WHERE pay_year_month=? AND status='DRAFT'",
                ym().toString());
        search();
        message.setText(n + "건 확정했습니다.");
    }

    private void pay() throws Exception {
        if (!confirm(ym() + " 의 확정(CONFIRMED) 급여를 전부 지급(PAID) 처리할까요?", "지급 처리")) return;
        int n = ScreenDAO.update("UPDATE payroll SET status='PAID' WHERE pay_year_month=? AND status='CONFIRMED'",
                ym().toString());
        search();
        message.setText(n + "건 지급 처리했습니다.");
    }

    private void openPayslip() throws Exception {
        Object[] row = selected();
        new PayslipDialog(SwingUtilities.getWindowAncestor(this), ((Number) row[PAYROLL_ID]).intValue()).setVisible(true);
    }
}
