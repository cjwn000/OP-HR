package hr.user;

import hr.common.*;
import hr.dao.ScreenDAO;
import javax.swing.*;
import java.awt.*;

public class HomePanel extends ScreenPanel {

    private final JPanel grid = new JPanel(new GridLayout(2, 2, 12, 12));
    private final UserMainFrame frame;
    private final JLabel profile = new JLabel();

    public HomePanel(UserMainFrame frame) {
        super("홈");
        this.frame = frame;

        body.add(profile, BorderLayout.NORTH);
        body.add(grid);
    }

    private JPanel card(String title, String target, JComponent content) {
        JPanel p = new JPanel(new BorderLayout(8, 8));

        p.setBorder(BorderFactory.createTitledBorder(title));
        p.add(content);

        JButton b = new JButton("상세 보기");

        b.addActionListener(e -> frame.showScreen(target));

        p.add(b, BorderLayout.SOUTH);
        grid.add(p);

        return p;
    }

    private JTextArea area(String s) {
        JTextArea a = new JTextArea(s);

        a.setEditable(false);
        a.setLineWrap(true);
        a.setWrapStyleWord(true);

        return a;
    }

    public void refresh() throws Exception {
        grid.removeAll();

        int emp = Session.employeeId;

        var info = ScreenDAO.query(
                "SELECT d.dept_name,p.position_name,t.type_name "
                        + "FROM employees e "
                        + "JOIN departments d ON d.dept_id=e.dept_id "
                        + "JOIN positions p ON p.position_id=e.position_id "
                        + "JOIN employment_types t ON t.employment_type_id=e.employment_type_id "
                        + "WHERE e.employee_id=?",
                emp
        );

        profile.setText(
                "안녕하세요, " + Session.name + "님 | "
                        + java.time.LocalDate.now()
                        + (info.isEmpty() ? "" : " | "
                        + String.join(" / ", java.util.Arrays.stream(info.get(0))
                        .map(this::text).toList()))
        );

        var today = ScreenDAO.query(
                "SELECT s.schedule_name,s.start_time,s.end_time,"
                        + "a.clock_in,a.clock_out,a.status "
                        + "FROM attendance a "
                        + "JOIN work_schedules s ON a.schedule_id=s.schedule_id "
                        + "WHERE a.employee_id=? AND a.work_date=CURDATE()",
                emp
        );

        var mins = ScreenDAO.query(
                "SELECT COALESCE(SUM(work_minutes),0) "
                        + "FROM attendance "
                        + "WHERE employee_id=? "
                        + "AND work_date BETWEEN DATE_FORMAT(CURDATE(),'%Y-%m-01') AND CURDATE()",
                emp
        );

        long m = ((Number) mins.get(0)[0]).longValue();

        String clock = "오늘 근태 기록 없음";

        if (!today.isEmpty()) {
            var r = today.get(0);

            clock = text(r[0]) + " " + text(r[1]) + " ~ " + text(r[2])
                    + "\n출근: " + text(r[3])
                    + "\n퇴근: " + text(r[4])
                    + "\n상태: " + text(r[5]);
        }

        card(
                "출퇴근",
                "USR-03",
                area(clock + "\n이번 달 근무: " + m / 60 + "시간 " + m % 60 + "분")
        );

        var leave = ScreenDAO.query(
                "SELECT t.annual_limit,COALESCE("
                        + "(SELECT SUM(l.used_days) "
                        + "FROM leave_requests l "
                        + "WHERE l.employee_id=? "
                        + "AND l.leave_type_id=t.leave_type_id "
                        + "AND l.status='APPROVED' "
                        + "AND YEAR(l.start_date)=YEAR(CURDATE())),0) "
                        + "FROM leave_types t "
                        + "WHERE t.leave_name='연차'",
                emp
        );

        JPanel lp = new JPanel(new BorderLayout());

        if (!leave.isEmpty() && leave.get(0)[0] != null) {
            double limit = ((Number) leave.get(0)[0]).doubleValue(),
                    used = ((Number) leave.get(0)[1]).doubleValue();

            JProgressBar bar = new JProgressBar(
                    0, Math.max(1, (int) (limit * 10))
            );

            bar.setValue((int) (Math.max(0, limit - used) * 10));
            bar.setStringPainted(true);
            bar.setString("잔여 연차: " + (limit - used) + "일 / " + limit + "일");

            lp.add(bar, BorderLayout.NORTH);
        }

        JTable lt = table("유형", "시작일", "종료일", "상태");

        fill(lt, ScreenDAO.query(
                "SELECT t.leave_name,l.start_date,l.end_date,l.status "
                        + "FROM leave_requests l "
                        + "JOIN leave_types t ON l.leave_type_id=t.leave_type_id "
                        + "WHERE l.employee_id=? "
                        + "ORDER BY l.requested_at DESC LIMIT 3",
                emp
        ));

        lp.add(new JScrollPane(lt));

        card("휴가", "USR-06", lp);

        var pay = ScreenDAO.query(
                "SELECT pay_year_month,net_amount "
                        + "FROM payroll "
                        + "WHERE employee_id=? "
                        + "AND status IN ('CONFIRMED','PAID') "
                        + "ORDER BY pay_year_month DESC LIMIT 1",
                emp
        );

        card(
                "최근 급여",
                "USR-07",
                area(pay.isEmpty() ? "확정 급여 없음"
                        : text(pay.get(0)[0])
                        + "\n실지급액: " + money(pay.get(0)[1]))
        );

        DefaultListModel<String> notices = new DefaultListModel<>();

        for (var r : ScreenDAO.query(
                "SELECT is_pinned,title,created_at "
                        + "FROM notices "
                        + "ORDER BY is_pinned DESC,created_at DESC LIMIT 4"
        ))
            notices.addElement(
                    (Boolean.TRUE.equals(r[0]) ? "[고정] " : "")
                            + text(r[1]) + " / " + text(r[2])
            );

        card(
                "최근 공지",
                "USR-09",
                new JScrollPane(new JList<>(notices))
        );

        grid.revalidate();
        grid.repaint();
    }
}