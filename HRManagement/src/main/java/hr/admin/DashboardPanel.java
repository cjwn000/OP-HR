package hr.admin;

import hr.common.ScreenPanel;
import hr.dao.ScreenDAO;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.sql.SQLException;
import java.time.LocalTime;
import java.util.stream.Collectors;

/**
 * ADM-01 관리자 대시보드 (조회 전용).
 * 인사·근태·휴가·급여 현황 요약 카드 5개 + 승인 대기 휴가 + 고정 공지.
 * 카드/행 클릭 시 해당 관리 화면으로 이동만 하고, 실제 처리는 이동한 화면에서 한다.
 */
public class DashboardPanel extends ScreenPanel {

    private final AdminMainFrame frame;

    private final JLabel active = new JLabel("-");
    private final JLabel attend = new JLabel("-");
    private final JLabel pending = new JLabel("-");
    private final JLabel expiring = new JLabel("-");
    private final JLabel payroll = new JLabel("-");

    private final JTable leaves = table("신청일", "사번", "이름", "유형", "기간", "일수");
    private final DefaultListModel<String> notices = new DefaultListModel<>();

    // 60초 자동 새로고침 - 다른 화면을 보고 있을 때는 조회하지 않는다
    private final Timer timer = new Timer(60_000, e -> {
        if (isShowing()) reload();
    });

    public DashboardPanel(AdminMainFrame frame) {
        super("대시보드");
        this.frame = frame;

        JPanel cards = new JPanel(new GridLayout(1, 5, 12, 12));
        cards.add(card("재직 직원", active, null));
        cards.add(card("오늘 출근 / 지각", attend, null));
        cards.add(card("승인 대기 휴가", pending, "ADM-12"));
        cards.add(card("계약 만료 30일 이내", expiring, "ADM-02"));
        cards.add(card("이번 달 급여", payroll, null));

        leaves.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) frame.showScreen("ADM-12");
            }
        });

        JPanel lists = new JPanel(new GridLayout(1, 2, 12, 12));
        lists.add(titled("승인 대기 휴가 (최근 5건)", new JScrollPane(leaves)));
        lists.add(titled("고정 공지", new JScrollPane(new JList<>(notices))));

        JButton refresh = new JButton("새로고침");
        refresh.addActionListener(e -> reload());

        JPanel south = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        south.add(refresh);
        south.add(new JLabel("   카드 클릭 / 표 행 더블클릭 시 해당 관리 화면으로 이동"));

        body.add(cards, BorderLayout.NORTH);
        body.add(lists, BorderLayout.CENTER);
        body.add(south, BorderLayout.SOUTH);
    }

    @Override
    public void refresh() throws Exception {
        active.setText(count("SELECT COUNT(*) FROM employees WHERE status='ACTIVE'") + "명");

        Object[] a = ScreenDAO.query(
                "SELECT COUNT(*), COALESCE(SUM(status='LATE'),0) FROM attendance "
                        + "WHERE work_date=CURDATE() AND clock_in IS NOT NULL").get(0);
        attend.setText(a[0] + " / " + a[1]);

        pending.setText(count("SELECT COUNT(*) FROM leave_requests WHERE status='PENDING'") + "건");

        expiring.setText(count(
                "SELECT COUNT(*) FROM employees WHERE status='ACTIVE' "
                        + "AND contract_end BETWEEN CURDATE() AND CURDATE()+INTERVAL 30 DAY") + "명");

        var pay = ScreenDAO.query(
                "SELECT status, COUNT(*) FROM payroll "
                        + "WHERE pay_year_month=DATE_FORMAT(CURDATE(),'%Y-%m') GROUP BY status");
        payroll.setText(pay.isEmpty() ? "미계산" : pay.stream()
                .map(r -> r[0] + " " + r[1])
                .collect(Collectors.joining("<br>", "<html>", "</html>")));

        fill(leaves, ScreenDAO.query(
                "SELECT DATE_FORMAT(lr.requested_at,'%m-%d'), e.employee_no, e.name, lt.leave_name, "
                        + "CONCAT(DATE_FORMAT(lr.start_date,'%m-%d'),'~',DATE_FORMAT(lr.end_date,'%m-%d')), "
                        + "lr.used_days "
                        + "FROM leave_requests lr "
                        + "JOIN employees e ON lr.employee_id=e.employee_id "
                        + "JOIN leave_types lt ON lr.leave_type_id=lt.leave_type_id "
                        + "WHERE lr.status='PENDING' ORDER BY lr.requested_at DESC LIMIT 5"));

        notices.clear();
        for (Object[] r : ScreenDAO.query(
                "SELECT title FROM notices WHERE is_pinned=TRUE ORDER BY created_at DESC LIMIT 5"))
            notices.addElement("[고정] " + r[0]);

        message.setText("마지막 갱신 " + LocalTime.now().withNano(0) + " · 60초마다 자동 갱신");
    }

    // 프레임이 dispose(로그아웃)되면 타이머도 멈춘다
    @Override
    public void addNotify() {
        super.addNotify();
        timer.start();
    }

    @Override
    public void removeNotify() {
        timer.stop();
        super.removeNotify();
    }

    private Object count(String sql) throws SQLException {
        return ScreenDAO.query(sql).get(0)[0];
    }

    private JPanel card(String title, JLabel value, String target) {
        JPanel p = new JPanel(new BorderLayout(4, 4));
        p.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Color.LIGHT_GRAY),
                BorderFactory.createEmptyBorder(10, 12, 10, 12)));

        value.setFont(value.getFont().deriveFont(Font.BOLD, 22f));
        p.add(new JLabel(title), BorderLayout.NORTH);
        p.add(value);

        if (target != null) {
            p.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            p.setToolTipText("클릭하면 해당 관리 화면으로 이동");
            p.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    frame.showScreen(target);
                }
            });
        }
        return p;
    }

    private JPanel titled(String title, JComponent content) {
        JPanel p = new JPanel(new BorderLayout());
        p.setBorder(BorderFactory.createTitledBorder(title));
        p.add(content);
        return p;
    }
}
