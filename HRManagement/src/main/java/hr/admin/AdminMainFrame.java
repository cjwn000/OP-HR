package hr.admin;

import hr.attendance.AttendanceManagePanel;
import hr.common.HeaderPanel;
import hr.common.ScreenPanel;
import hr.common.Session;
import hr.payroll.EmployeeAllowancePanel;
import hr.payroll.PayrollPanel;
import user1.performance.performanceAD.PerformanceAdminPanel;

import javax.swing.*;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.TreePath;
import javax.swing.tree.TreeSelectionModel;
import java.awt.*;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/*
관리자 프레임 상단 세션값 + 시간값
* 좌측 메뉴 클릭으로 클래스 연결/ 기존 틀(상단/메뉴/메인화면 등) 유지
* 전체 화면 등 화면 늘림에 대한 동적 반응/ 메뉴칸 축소기능
* 관리자 초기 화면 배치와 클래스 연결
*/

/**
 * ADM-01 관리자 메인 프레임.
 * NORTH 상단 바(HeaderPanel) / WEST JTree 메뉴(접기 가능) / CENTER CardLayout.
 * 각 화면 패널은 메뉴에서 처음 선택될 때 생성한다(지연 로딩).
 */
public class AdminMainFrame extends JFrame {

    private record Menu(String id, String name) {
        @Override
        public String toString() {
            return name;
        }
    }

    private final CardLayout cardLayout = new CardLayout();
    private final JPanel cards = new JPanel(cardLayout);
    private final Map<String, Supplier<JPanel>> factories = new HashMap<>();
    private final Map<String, JPanel> screens = new HashMap<>();
    private final Map<String, TreePath> paths = new HashMap<>();
    private final JTree tree;

    public AdminMainFrame() {
        super(Session.username + " - 관리자 계정 로그인");

        if (!"ADMIN".equals(Session.role)) {
            throw new IllegalStateException("관리자 권한이 없는 계정입니다.");
        }

        DefaultMutableTreeNode root = new DefaultMutableTreeNode("HRMS");

        // ▼ 팀원별로 자기 화면 한 줄만 추가 (null = 구현 예정 안내 화면)
        menu(root, "ADM-01", "대시보드", () -> new DashboardPanel(this));

        DefaultMutableTreeNode hr = group(root, "인사관리");
        menu(hr, "ADM-02", "직원 목록", EmployeeListPanel::new);
        menu(hr, "ADM-04", "계정·권한", AccountManagePanel::new);

        DefaultMutableTreeNode master = group(root, "기준정보");
        menu(master, "ADM-05", "부서", DepartmentPanel::new);
        menu(master, "ADM-06", "직급", PositionPanel::new);
        menu(master, "ADM-07", "고용형태", EmploymentTypePanel::new);
        menu(master, "ADM-08", "근무표", WorkSchedulePanel::new);
        menu(master, "ADM-09", "휴가 유형", LeaveTypePanel::new);
        menu(master, "ADM-10", "수당·공제 항목", AllowanceTypePanel::new);

        DefaultMutableTreeNode attend = group(root, "근태·휴가");
        menu(attend, "ADM-11", "근태 기록", AttendanceManagePanel::new);
        menu(attend, "ADM-12", "휴가 승인",
                () -> new LeaveApprovalPanel(Session.employeeId));

        DefaultMutableTreeNode pay = group(root, "급여");
        menu(pay, "ADM-13", "기본급 이력", SalaryHistoryPanel::new);
        menu(pay, "ADM-14", "직원별 수당", EmployeeAllowancePanel::new);
        menu(pay, "ADM-15", "급여 산정·확정", PayrollPanel::new);

        DefaultMutableTreeNode etc = group(root, "평가·공지");
        menu(etc, "ADM-17", "인사평가", PerformanceAdminPanel::new);
        menu(etc, "ADM-18", "공지사항 관리", NoticeManagementPanel::new);

        tree = new JTree(root);
        tree.setRootVisible(false);
        tree.getSelectionModel().setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);
        for (int i = 0; i < tree.getRowCount(); i++) tree.expandRow(i);

        tree.addTreeSelectionListener(e -> {
            Object node = ((DefaultMutableTreeNode) e.getPath().getLastPathComponent()).getUserObject();
            if (node instanceof Menu m) open(m.id());
        });

        // 좌측 메뉴는 분할 바의 화살표로 접고 펼 수 있다
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, new JScrollPane(tree), cards);
        split.setOneTouchExpandable(true);
        split.setDividerLocation(170);

        setLayout(new BorderLayout());
        add(new HeaderPanel(this), BorderLayout.NORTH);
        add(split, BorderLayout.CENTER);

        setSize(1200, 750);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(EXIT_ON_CLOSE);

        showScreen("ADM-01");
    }

    /** 다른 화면(대시보드 카드 등)에서 호출. 메뉴 선택을 바꾸면 선택 리스너가 화면을 연다. */
    public void showScreen(String id) {
        tree.setSelectionPath(paths.get(id));
    }

    private void open(String id) {
        JPanel panel = screens.get(id);

        if (panel == null) {
            panel = factories.get(id).get();
            screens.put(id, panel);
            cards.add(panel, id);
        }

        cardLayout.show(cards, id);

        if (panel instanceof ScreenPanel screen) {
            screen.reload();
        }
    }

    private DefaultMutableTreeNode group(DefaultMutableTreeNode root, String name) {
        DefaultMutableTreeNode node = new DefaultMutableTreeNode(name);
        root.add(node);
        return node;
    }

    private void menu(DefaultMutableTreeNode parent, String id, String name, Supplier<JPanel> factory) {
        DefaultMutableTreeNode node = new DefaultMutableTreeNode(new Menu(id, name));
        parent.add(node);
        paths.put(id, new TreePath(node.getPath()));
        factories.put(id, factory != null ? factory : () -> placeholder(id, name));
    }

    private JPanel placeholder(String id, String name) {
        JPanel p = new JPanel(new BorderLayout());
        p.add(new JLabel(id + " " + name + " (구현 예정)", SwingConstants.CENTER));
        return p;
    }
}
