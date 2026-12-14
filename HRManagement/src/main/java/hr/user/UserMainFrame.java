package hr.user;

import user1.performance.attendance.ClockPanel;
import user1.performance.attendance.MyAttendancePanel;
import hr.common.HeaderPanel;
import hr.common.ScreenPanel;
import user1.performance.leave.LeaveHistoryPanel;
import user1.performance.leave.LeaveRequestPanel;

import javax.swing.*;
import java.awt.*;
import java.util.HashMap;
import java.util.Map;

public class UserMainFrame extends JFrame {
    private final CardLayout cardLayout = new CardLayout();
    private final JPanel cards = new JPanel(cardLayout);
    private final Map<String, JPanel> screens = new HashMap<>();

    public UserMainFrame() {
        super("HRMS - 사용자");
        setLayout(new BorderLayout());

        add(new HeaderPanel(this), BorderLayout.NORTH);
        add(cards, BorderLayout.CENTER);

        JPanel menu = new JPanel(new GridLayout(0, 1, 4, 4));
        add(menu, BorderLayout.WEST);

        register(menu, "USR-01", "홈", new HomePanel(this));
        register(menu, "USR-02", "내 인사정보", new MyProfilePanel());
        register(menu, "USR-03", "출퇴근", new ClockPanel());
        register(menu, "USR-04", "내 근태", new MyAttendancePanel());
        register(menu, "USR-05", "휴가 신청", new LeaveRequestPanel());
        register(menu, "USR-06", "휴가 내역", new LeaveHistoryPanel());
        register(menu, "USR-07", "급여 명세", new PayrollStatementPanel());
        register(menu, "USR-08", "평가 결과", new hr.performance.MyEvaluationPanel());
        register(menu, "USR-09", "공지사항", new NoticePanel());

        setSize(1200, 750);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(EXIT_ON_CLOSE);

        showScreen("USR-01");
    }

    public void showScreen(String id) {
        cardLayout.show(cards, id);

        if (screens.get(id) instanceof ScreenPanel panel) {
            panel.reload();
        }
    }

    private JPanel placeholder(String name) {
        JPanel p = new JPanel(new BorderLayout());
        p.add(new JLabel(name + " (팀원" +
                " 구현 예정)", SwingConstants.CENTER));
        return p;
    }

    private void register(JPanel menu, String id, String name, JPanel panel) {
        screens.put(id, panel);
        cards.add(panel, id);

        JButton button = new JButton(name);
        button.addActionListener(e -> showScreen(id));
        menu.add(button);
    }
}