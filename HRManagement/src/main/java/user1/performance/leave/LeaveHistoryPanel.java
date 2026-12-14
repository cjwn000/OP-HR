package user1.performance.leave;

import user1.performance.leave.LeaveDAO.LeaveRequest;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.ItemEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * USR-06 휴가 내역 (UserMainFrame 의 CardLayout 카드).
 *
 * 레이아웃: BorderLayout
 *   NORTH  : FlowLayout 조회 조건 [연도 JComboBox, 상태 JRadioButton(전체/대기/승인/반려/취소)]
 *   CENTER : 신청 내역 JTable (상태별 색상, 더블클릭 상세)
 *   SOUTH  : 건수 요약 + [신청 취소] 버튼 (대기 상태 행 선택 시에만 활성)
 *
 * 조회: leave_requests JOIN leave_types LEFT JOIN employees(승인자) WHERE employee_id = Session.employeeId
 * 취소: status = 'CANCELLED' UPDATE (DELETE 하지 않음)
 */
public class LeaveHistoryPanel extends JPanel {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final String ALL_YEARS = "전체";

    private final LeaveDAO dao = new LeaveDAO();

    private final JComboBox<String> yearCombo = new JComboBox<>();
    private final JRadioButton allRadio = new JRadioButton("전체", true);
    private final JRadioButton pendingRadio = new JRadioButton("대기");
    private final JRadioButton approvedRadio = new JRadioButton("승인");
    private final JRadioButton rejectedRadio = new JRadioButton("반려");
    private final JRadioButton cancelledRadio = new JRadioButton("취소");

    private final DefaultTableModel model = new DefaultTableModel(
            new String[]{"신청일", "휴가 유형", "기간", "일수", "사유", "상태", "처리자", "처리일"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable table = new JTable(model);
    private final List<LeaveRequest> rows = new ArrayList<>();

    private final JLabel summaryLabel = new JLabel(" ");
    private final JButton cancelButton = new JButton("신청 취소");

    public LeaveHistoryPanel() {
        setLayout(new BorderLayout(10, 10));
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        int thisYear = LocalDate.now().getYear();
        yearCombo.addItem(ALL_YEARS);
        for (int y = thisYear + 1; y >= thisYear - 3; y--) yearCombo.addItem(String.valueOf(y));
        yearCombo.setSelectedItem(String.valueOf(thisYear));

        add(buildFilter(), BorderLayout.NORTH);
        add(buildTable(), BorderLayout.CENTER);
        add(buildBottom(), BorderLayout.SOUTH);

        yearCombo.addItemListener(e -> {
            if (e.getStateChange() == ItemEvent.SELECTED) loadData();
        });
        for (JRadioButton r : new JRadioButton[]{allRadio, pendingRadio, approvedRadio, rejectedRadio, cancelledRadio}) {
            r.addItemListener(e -> {
                if (e.getStateChange() == ItemEvent.SELECTED) loadData();
            });
        }
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) updateCancelButton();
        });
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && selected() != null) showDetail(selected());
            }
        });
        cancelButton.addActionListener(e -> onCancel());

        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                loadData();
            }
        });
        loadData();
    }

    // ================================================================ UI

    private JPanel buildFilter() {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        JLabel title = new JLabel("휴가 내역");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 16f));
        p.add(title);
        p.add(new JLabel("   연도"));
        p.add(yearCombo);
        p.add(new JLabel("   상태"));
        ButtonGroup group = new ButtonGroup();
        for (JRadioButton r : new JRadioButton[]{allRadio, pendingRadio, approvedRadio, rejectedRadio, cancelledRadio}) {
            group.add(r);
            p.add(r);
        }
        return p;
    }

    private JScrollPane buildTable() {
        table.setRowHeight(24);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getTableHeader().setReorderingAllowed(false);
        table.setFillsViewportHeight(true);
        table.getColumnModel().getColumn(4).setPreferredWidth(220);
        table.getColumnModel().getColumn(5).setCellRenderer(new StatusRenderer());
        table.setToolTipText("행을 더블클릭하면 상세 내용을 볼 수 있습니다.");
        return new JScrollPane(table);
    }

    private JPanel buildBottom() {
        JPanel p = new JPanel(new BorderLayout());
        summaryLabel.setForeground(Color.DARK_GRAY);
        p.add(summaryLabel, BorderLayout.WEST);
        cancelButton.setEnabled(false);
        p.add(cancelButton, BorderLayout.EAST);
        return p;
    }

    // ================================================================ 동작

    public void loadData() {
        String y = (String) yearCombo.getSelectedItem();
        Integer year = y == null || ALL_YEARS.equals(y) ? null : Integer.valueOf(y);
        try {
            List<LeaveRequest> list = dao.findMyRequests(year, selectedStatus());
            model.setRowCount(0);
            rows.clear();
            int pending = 0, approved = 0, approvedDays = 0;
            for (LeaveRequest r : list) {
                rows.add(r);
                model.addRow(new Object[]{
                        r.requestedAt == null ? "-" : r.requestedAt.toLocalDate().toString(),
                        r.leaveName,
                        r.startDate.equals(r.endDate) ? r.startDate.toString() : r.startDate + " ~ " + r.endDate,
                        r.days + "일",
                        r.reason,
                        LeaveDAO.statusLabel(r.status),
                        r.approverName == null ? "-" : r.approverName,
                        r.processedAt == null ? "-" : r.processedAt.format(DT_FMT)
                });
                if (LeaveDAO.PENDING.equals(r.status)) pending++;
                if (LeaveDAO.APPROVED.equals(r.status)) {
                    approved++;
                    approvedDays += r.days;
                }
            }
            summaryLabel.setText(String.format("총 %d건 · 대기 %d건 · 승인 %d건 (%d일)",
                    list.size(), pending, approved, approvedDays));
            updateCancelButton();
        } catch (Exception ex) {
            showError(ex);
        }
    }

    private String selectedStatus() {
        if (pendingRadio.isSelected()) return LeaveDAO.PENDING;
        if (approvedRadio.isSelected()) return LeaveDAO.APPROVED;
        if (rejectedRadio.isSelected()) return LeaveDAO.REJECTED;
        if (cancelledRadio.isSelected()) return LeaveDAO.CANCELLED;
        return null;
    }

    private LeaveRequest selected() {
        int row = table.getSelectedRow();
        return row < 0 ? null : rows.get(table.convertRowIndexToModel(row));
    }

    private void updateCancelButton() {
        LeaveRequest r = selected();
        cancelButton.setEnabled(r != null && LeaveDAO.PENDING.equals(r.status));
    }

    private void onCancel() {
        LeaveRequest r = selected();
        if (r == null) return;
        int answer = JOptionPane.showConfirmDialog(this,
                String.format("%s  %s ~ %s 신청을 취소할까요?", r.leaveName, r.startDate, r.endDate),
                "신청 취소", JOptionPane.YES_NO_OPTION);
        if (answer != JOptionPane.YES_OPTION) return;
        try {
            dao.cancelMyRequest(r.leaveId);
            loadData();   // DB 반영 성공 후 다시 조회
        } catch (Exception ex) {
            showError(ex);
            loadData();
        }
    }

    private void showDetail(LeaveRequest r) {
        JTextArea area = new JTextArea("""
                휴가 유형 : %s
                기간      : %s ~ %s (%d일)
                상태      : %s
                신청일시  : %s
                처리자    : %s
                처리일시  : %s

                [사유]
                %s
                """.formatted(r.leaveName, r.startDate, r.endDate, r.days, LeaveDAO.statusLabel(r.status),
                r.requestedAt == null ? "-" : r.requestedAt.format(DT_FMT),
                r.approverName == null ? "-" : r.approverName,
                r.processedAt == null ? "-" : r.processedAt.format(DT_FMT),
                r.reason == null ? "" : r.reason), 12, 36);
        area.setEditable(false);
        area.setLineWrap(true);
        JOptionPane.showMessageDialog(this, new JScrollPane(area), "휴가 상세", JOptionPane.INFORMATION_MESSAGE);
    }

    private void showError(Exception ex) {
        String msg = ex instanceof java.sql.SQLException ? "DB 오류: " + ex.getMessage() : ex.getMessage();
        JOptionPane.showMessageDialog(this, msg, "휴가 내역", JOptionPane.WARNING_MESSAGE);
    }

    /** 상태별 색상 */
    static class StatusRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean focus, int row, int col) {
            super.getTableCellRendererComponent(t, v, sel, focus, row, col);
            setHorizontalAlignment(CENTER);
            setFont(getFont().deriveFont(Font.BOLD));
            if (!sel) {
                switch (String.valueOf(v)) {
                    case "승인" -> setForeground(new Color(0x2E7D32));
                    case "반려" -> setForeground(new Color(0xC62828));
                    case "대기" -> setForeground(new Color(0xE65100));
                    default -> setForeground(Color.GRAY);
                }
            }
            return this;
        }
    }
}
