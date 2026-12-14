package user1.performance.performanceAD;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.ItemEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;

/**
 * ADM-17 인사평가 관리 (AdminMainFrame 의 CardLayout 카드).
 *
 * 레이아웃: BorderLayout
 *   NORTH  : FlowLayout 검색 [부서 JComboBox, 평가기간 JComboBox, 이름/사번 JTextField(Enter 검색), 조회]
 *   CENTER : 평가 목록 JTable (등급 색상) + 하단 건수·평균
 *   EAST   : GridBagLayout 입력 폼 [부서→직원 JComboBox, 평가기간, 점수 JSpinner+JSlider 연동, 등급, 코멘트]
 *            버튼 GridLayout(1x4) [신규, 등록, 수정, 삭제]
 *
 * 테이블: performance (주), employees·departments (참조)
 * 표 행 클릭 → 폼에 불러오기(수정 모드). DB 저장 성공 후에만 표 다시 조회.
 */
public class PerformanceAdminPanel extends JPanel {

    private static final String ALL = "전체";

    private final PerformanceAdminDAO dao = new PerformanceAdminDAO();

    // 검색 조건
    private final JComboBox<Object> deptFilter = new JComboBox<>();
    private final JComboBox<String> periodFilter = new JComboBox<>();
    private final JTextField keywordField = new JTextField(10);
    private final JButton searchButton = new JButton("조회");

    // 목록
    private final DefaultTableModel model = new DefaultTableModel(
            new String[]{"평가기간", "사번", "이름", "부서", "점수", "등급", "평가자", "등록일"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }

        @Override
        public Class<?> getColumnClass(int col) {
            return col == 4 ? Integer.class : String.class;   // 점수 정렬을 숫자로
        }
    };
    private final JTable table = new JTable(model);
    private final List<Evaluation> rows = new ArrayList<>();
    private final JLabel statLabel = new JLabel(" ");

    // 입력 폼
    private final JComboBox<Object> deptCombo = new JComboBox<>();
    private final JComboBox<PerformanceAdminDAO.EmployeeItem> employeeCombo = new JComboBox<>();
    private final JTextField periodField = new JTextField(PerformanceAdminDAO.currentPeriod(), 10);
    private final JSpinner scoreSpinner = new JSpinner(new SpinnerNumberModel(80, 0, 100, 1));
    private final JSlider scoreSlider = new JSlider(0, 100, 80);
    private final JLabel gradeLabel = new JLabel("A", SwingConstants.CENTER);
    private final JTextArea commentArea = new JTextArea(6, 20);
    private final JLabel modeLabel = new JLabel("신규 등록");

    private final JButton newButton = new JButton("신규");
    private final JButton insertButton = new JButton("등록");
    private final JButton updateButton = new JButton("수정");
    private final JButton deleteButton = new JButton("삭제");

    /** 폼에 불러온 평가 (null = 신규 모드) */
    private Evaluation editing;
    /** 콤보 채우는 중에는 ItemListener 무시 */
    private boolean loadingCombos;

    public PerformanceAdminPanel() {
        setLayout(new BorderLayout(10, 10));
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        add(buildSearch(), BorderLayout.NORTH);
        add(buildList(), BorderLayout.CENTER);
        add(buildForm(), BorderLayout.EAST);

        // ---- 이벤트
        searchButton.addActionListener(e -> loadList());
        keywordField.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) loadList();
            }
        });
        deptFilter.addItemListener(e -> {
            if (!loadingCombos && e.getStateChange() == ItemEvent.SELECTED) loadList();
        });
        periodFilter.addItemListener(e -> {
            if (!loadingCombos && e.getStateChange() == ItemEvent.SELECTED) loadList();
        });
        deptCombo.addItemListener(e -> {
            if (!loadingCombos && e.getStateChange() == ItemEvent.SELECTED) loadEmployees(null);
        });
        // 점수 JSpinner ↔ JSlider 연동
        scoreSpinner.addChangeListener(e -> {
            int v = (Integer) scoreSpinner.getValue();
            if (scoreSlider.getValue() != v) scoreSlider.setValue(v);
            updateGrade();
        });
        scoreSlider.addChangeListener(e -> {
            if (!scoreSpinner.getValue().equals(scoreSlider.getValue())) scoreSpinner.setValue(scoreSlider.getValue());
        });
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int row = table.getSelectedRow();
                if (row >= 0) loadIntoForm(rows.get(table.convertRowIndexToModel(row)));
            }
        });
        newButton.addActionListener(e -> clearForm());
        insertButton.addActionListener(e -> onInsert());
        updateButton.addActionListener(e -> onUpdate());
        deleteButton.addActionListener(e -> onDelete());

        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                reloadAll();
            }
        });
        reloadAll();
        clearForm();
    }

    // ================================================================ UI

    private JPanel buildSearch() {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        JLabel title = new JLabel("인사평가 관리");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 16f));
        p.add(title);
        p.add(new JLabel("   부서"));
        p.add(deptFilter);
        p.add(new JLabel("평가기간"));
        p.add(periodFilter);
        p.add(new JLabel("이름/사번"));
        keywordField.setToolTipText("입력 후 Enter");
        p.add(keywordField);
        p.add(searchButton);
        return p;
    }

    private JPanel buildList() {
        table.setRowHeight(24);
        table.setAutoCreateRowSorter(true);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getTableHeader().setReorderingAllowed(false);
        table.setFillsViewportHeight(true);
        table.getColumnModel().getColumn(5).setCellRenderer(new GradeRenderer());

        JPanel p = new JPanel(new BorderLayout(0, 6));
        p.add(new JScrollPane(table), BorderLayout.CENTER);
        statLabel.setForeground(Color.DARK_GRAY);
        p.add(statLabel, BorderLayout.SOUTH);
        return p;
    }

    private JPanel buildForm() {
        JPanel form = new JPanel(new GridBagLayout());
        form.setPreferredSize(new Dimension(330, 0));
        form.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder("평가 입력"),
                BorderFactory.createEmptyBorder(4, 8, 8, 8)));
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(4, 2, 4, 2);
        c.fill = GridBagConstraints.HORIZONTAL;

        modeLabel.setForeground(new Color(0x1565C0));
        modeLabel.setFont(modeLabel.getFont().deriveFont(Font.BOLD));
        c.gridx = 0;
        c.gridy = 0;
        c.gridwidth = 2;
        form.add(modeLabel, c);
        c.gridwidth = 1;

        int y = 1;
        addRow(form, c, y++, "부서", deptCombo);
        addRow(form, c, y++, "직원", employeeCombo);
        periodField.setToolTipText("예: 2026-H1, 2026-H2, 2026-Q4");
        addRow(form, c, y++, "평가기간", periodField);

        JPanel scoreRow = new JPanel(new BorderLayout(6, 0));
        scoreRow.add(scoreSpinner, BorderLayout.WEST);
        scoreSlider.setMajorTickSpacing(20);
        scoreSlider.setPaintTicks(true);
        scoreRow.add(scoreSlider, BorderLayout.CENTER);
        addRow(form, c, y++, "점수", scoreRow);

        gradeLabel.setFont(gradeLabel.getFont().deriveFont(Font.BOLD, 22f));
        gradeLabel.setOpaque(true);
        gradeLabel.setPreferredSize(new Dimension(48, 34));
        JPanel gradeRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        gradeRow.add(gradeLabel);
        JLabel gradeHint = new JLabel("   S≥90  A≥80  B≥70  C≥60  D");
        gradeHint.setForeground(Color.GRAY);
        gradeHint.setFont(gradeHint.getFont().deriveFont(11f));
        gradeRow.add(gradeHint);
        addRow(form, c, y++, "등급", gradeRow);

        commentArea.setLineWrap(true);
        commentArea.setWrapStyleWord(true);
        c.weighty = 1;
        c.fill = GridBagConstraints.BOTH;
        addRow(form, c, y++, "코멘트", new JScrollPane(commentArea));
        c.weighty = 0;
        c.fill = GridBagConstraints.HORIZONTAL;

        JPanel buttons = new JPanel(new GridLayout(1, 4, 4, 0));
        buttons.add(newButton);
        buttons.add(insertButton);
        buttons.add(updateButton);
        buttons.add(deleteButton);
        c.gridx = 0;
        c.gridy = y;
        c.gridwidth = 2;
        form.add(buttons, c);
        return form;
    }

    private static void addRow(JPanel p, GridBagConstraints c, int y, String name, Component comp) {
        GridBagConstraints lc = (GridBagConstraints) c.clone();
        lc.gridx = 0;
        lc.gridy = y;
        lc.weightx = 0;
        lc.fill = GridBagConstraints.NONE;
        lc.anchor = GridBagConstraints.NORTHWEST;
        JLabel l = new JLabel(name);
        l.setPreferredSize(new Dimension(58, 24));
        p.add(l, lc);
        c.gridx = 1;
        c.gridy = y;
        c.weightx = 1;
        p.add(comp, c);
    }

    // ================================================================ 조회

    /** 부서·기간 콤보, 목록, 폼 직원 콤보를 모두 다시 읽음 (다른 관리자 화면에서 바뀐 기준값 반영) */
    public void reloadAll() {
        try {
            loadingCombos = true;
            Object df = deptFilter.getSelectedItem(), dc = deptCombo.getSelectedItem();
            Object pf = periodFilter.getSelectedItem();
            deptFilter.removeAllItems();
            deptCombo.removeAllItems();
            deptFilter.addItem(ALL);
            deptCombo.addItem(ALL);
            for (PerformanceAdminDAO.Dept d : dao.findDepartments()) {
                deptFilter.addItem(d);
                deptCombo.addItem(d);
            }
            reselect(deptFilter, df);
            reselect(deptCombo, dc);

            periodFilter.removeAllItems();
            periodFilter.addItem(ALL);
            for (String p : dao.findPeriods()) periodFilter.addItem(p);
            if (pf != null) periodFilter.setSelectedItem(pf);
        } catch (Exception ex) {
            showError(ex);
        } finally {
            loadingCombos = false;
        }
        loadEmployees(editing == null ? null : editing.employeeId);
        loadList();
    }

    private static void reselect(JComboBox<Object> combo, Object prev) {
        if (prev instanceof PerformanceAdminDAO.Dept pd) {
            for (int i = 0; i < combo.getItemCount(); i++) {
                if (combo.getItemAt(i) instanceof PerformanceAdminDAO.Dept d && d.deptId == pd.deptId) {
                    combo.setSelectedIndex(i);
                    return;
                }
            }
        }
        combo.setSelectedIndex(0);
    }

    private void loadList() {
        Integer deptId = deptFilter.getSelectedItem() instanceof PerformanceAdminDAO.Dept d ? d.deptId : null;
        String p = (String) periodFilter.getSelectedItem();
        String period = p == null || ALL.equals(p) ? null : p;
        try {
            List<Evaluation> list = dao.findAll(deptId, period, keywordField.getText());
            model.setRowCount(0);
            rows.clear();
            int sum = 0;
            for (Evaluation v : list) {
                rows.add(v);
                sum += v.score;
                model.addRow(new Object[]{
                        v.period, v.employeeNo, v.employeeName, v.deptName, v.score, v.grade(),
                        v.evaluatorName == null ? "-" : v.evaluatorName,
                        v.createdAt == null ? "-" : v.createdAt.toLocalDate().toString()
                });
            }
            statLabel.setText(list.isEmpty() ? "조회 결과가 없습니다."
                    : String.format("총 %d건 · 평균 %.1f점", list.size(), (double) sum / list.size()));
        } catch (Exception ex) {
            showError(ex);
        }
    }

    /** 폼의 부서에 맞춰 직원 콤보 채우기. selectId 가 있으면 그 직원을 선택 */
    private void loadEmployees(Integer selectId) {
        Integer deptId = deptCombo.getSelectedItem() instanceof PerformanceAdminDAO.Dept d ? d.deptId : null;
        try {
            employeeCombo.removeAllItems();
            for (PerformanceAdminDAO.EmployeeItem e : dao.findEmployees(deptId)) {
                employeeCombo.addItem(e);
                if (selectId != null && e.employeeId == selectId) employeeCombo.setSelectedItem(e);
            }
        } catch (Exception ex) {
            showError(ex);
        }
    }

    // ================================================================ 폼

    private void loadIntoForm(Evaluation v) {
        editing = v;
        loadingCombos = true;
        deptCombo.setSelectedIndex(0);   // 전체 부서로 두고 해당 직원 선택
        loadingCombos = false;
        loadEmployees(v.employeeId);
        if (employeeCombo.getSelectedItem() == null || ((PerformanceAdminDAO.EmployeeItem) employeeCombo.getSelectedItem()).employeeId != v.employeeId) {
            // 퇴사 등으로 재직 목록에 없는 직원 → 표시용으로만 추가
            PerformanceAdminDAO.EmployeeItem item = new PerformanceAdminDAO.EmployeeItem(v.employeeId, v.employeeNo, v.employeeName, v.deptName);
            employeeCombo.addItem(item);
            employeeCombo.setSelectedItem(item);
        }
        employeeCombo.setEnabled(false);   // 수정 시 대상 직원은 바꾸지 않음
        deptCombo.setEnabled(false);
        periodField.setText(v.period);
        scoreSpinner.setValue(v.score);
        commentArea.setText(v.comment == null ? "" : v.comment);
        modeLabel.setText("수정 중: " + v.employeeName + " / " + v.period);
        insertButton.setEnabled(false);
        updateButton.setEnabled(true);
        deleteButton.setEnabled(true);
    }

    private void clearForm() {
        editing = null;
        table.clearSelection();
        deptCombo.setEnabled(true);
        employeeCombo.setEnabled(true);
        if (employeeCombo.getItemCount() > 0) employeeCombo.setSelectedIndex(0);
        periodField.setText(PerformanceAdminDAO.currentPeriod());
        scoreSpinner.setValue(80);
        commentArea.setText("");
        updateGrade();
        modeLabel.setText("신규 등록");
        insertButton.setEnabled(true);
        updateButton.setEnabled(false);
        deleteButton.setEnabled(false);
    }

    private void updateGrade() {
        String g = Evaluation.grade((Integer) scoreSpinner.getValue());
        gradeLabel.setText(g);
        gradeLabel.setBackground(gradeColor(g));
        gradeLabel.setForeground(Color.WHITE);
    }

    public static Color gradeColor(String g) {
        return switch (g) {
            case "S" -> new Color(0x6A1B9A);
            case "A" -> new Color(0x1565C0);
            case "B" -> new Color(0x2E7D32);
            case "C" -> new Color(0xEF6C00);
            default -> new Color(0xC62828);
        };
    }

    // ================================================================ CRUD

    private void onInsert() {
        PerformanceAdminDAO.EmployeeItem emp = (PerformanceAdminDAO.EmployeeItem) employeeCombo.getSelectedItem();
        if (emp == null) {
            JOptionPane.showMessageDialog(this, "평가할 직원을 선택하세요.");
            return;
        }
        try {
            dao.insert(emp.employeeId, periodField.getText(), (Integer) scoreSpinner.getValue(), commentArea.getText());
            JOptionPane.showMessageDialog(this, emp.name + " 님의 평가를 등록했습니다.");
            clearForm();
            reloadAll();   // 새 기간이 생겼을 수 있으므로 기간 콤보까지 다시 조회
        } catch (Exception ex) {
            showError(ex);
        }
    }

    private void onUpdate() {
        if (editing == null) return;
        try {
            dao.update(editing.evaluationId, periodField.getText(), (Integer) scoreSpinner.getValue(), commentArea.getText());
            JOptionPane.showMessageDialog(this, "수정했습니다.");
            clearForm();
            reloadAll();
        } catch (Exception ex) {
            showError(ex);
        }
    }

    private void onDelete() {
        if (editing == null) return;
        int answer = JOptionPane.showConfirmDialog(this,
                editing.employeeName + " 님의 '" + editing.period + "' 평가를 삭제할까요?\n삭제 후에는 되돌릴 수 없습니다.",
                "평가 삭제", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (answer != JOptionPane.YES_OPTION) return;
        try {
            dao.delete(editing.evaluationId);
            clearForm();
            reloadAll();
        } catch (Exception ex) {
            showError(ex);
        }
    }

    private void showError(Exception ex) {
        String msg = ex instanceof java.sql.SQLException ? "DB 오류: " + ex.getMessage() : ex.getMessage();
        JOptionPane.showMessageDialog(this, msg, "인사평가 관리", JOptionPane.WARNING_MESSAGE);
    }

    /** 등급 셀: 등급별 색 배지 */
    public static class GradeRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean focus, int row, int col) {
            super.getTableCellRendererComponent(t, v, sel, focus, row, col);
            setHorizontalAlignment(CENTER);
            setFont(getFont().deriveFont(Font.BOLD));
            if (!sel) setForeground(gradeColor(String.valueOf(v)));
            return this;
        }
    }
}
