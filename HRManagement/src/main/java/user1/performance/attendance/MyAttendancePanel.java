package user1.performance.attendance;

import user1.performance.attendance.AttendanceDAO.AttendanceRecord;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.ItemEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * USR-04 내 근태 (UserMainFrame 의 CardLayout 카드).
 *
 * 레이아웃: BorderLayout
 *   NORTH  : FlowLayout 조회 조건 [연도 JSpinner, 월 JComboBox, 상태 JComboBox, 조회 JButton]
 *   CENTER : 월별 근태 JTable (상태별 색상 렌더러, 더블클릭 시 상세)
 *   SOUTH  : GridLayout(1x5) 월 요약 [출근일수, 지각, 조퇴, 휴가/결근, 총 근무(연장)]
 *
 * 조회: attendance LEFT JOIN work_schedules WHERE employee_id = Session.employeeId AND work_date 해당 월
 */
public class MyAttendancePanel extends JPanel {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final String ALL = "전체";

    private final AttendanceDAO dao = new AttendanceDAO();

    private final JSpinner yearSpinner;
    private final JComboBox<Integer> monthCombo = new JComboBox<>();
    private final JComboBox<String> statusCombo = new JComboBox<>(
            new String[]{ALL, "정상", "지각", "조퇴", "휴가", "결근", "예정"});
    private final JButton searchButton = new JButton("조회");

    private final DefaultTableModel model = new DefaultTableModel(
            new String[]{"일자", "근무표", "출근", "퇴근", "휴게", "근무", "연장", "야간", "상태"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable table = new JTable(model);
    /** 표에 보이는 행과 같은 순서의 원본 기록 (상세 보기용) */
    private final List<AttendanceRecord> rows = new ArrayList<>();

    private final JLabel daysValue = summaryValue();
    private final JLabel lateValue = summaryValue();
    private final JLabel earlyValue = summaryValue();
    private final JLabel leaveValue = summaryValue();
    private final JLabel totalValue = summaryValue();

    public MyAttendancePanel() {
        setLayout(new BorderLayout(10, 10));
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        LocalDate today = LocalDate.now();
        yearSpinner = new JSpinner(new SpinnerNumberModel(today.getYear(), 2000, 2100, 1));
        JSpinner.NumberEditor yearEditor = new JSpinner.NumberEditor(yearSpinner, "#");
        yearEditor.getTextField().setColumns(4);
        yearSpinner.setEditor(yearEditor);
        for (int m = 1; m <= 12; m++) monthCombo.addItem(m);
        monthCombo.setSelectedItem(today.getMonthValue());

        add(buildFilter(), BorderLayout.NORTH);
        add(buildTable(), BorderLayout.CENTER);
        add(buildSummary(), BorderLayout.SOUTH);

        // 이벤트: 버튼(ActionListener), 월·상태 변경(ItemListener), 연도 변경(ChangeListener)
        searchButton.addActionListener(e -> loadData());
        monthCombo.addItemListener(e -> {
            if (e.getStateChange() == ItemEvent.SELECTED) loadData();
        });
        statusCombo.addItemListener(e -> {
            if (e.getStateChange() == ItemEvent.SELECTED) loadData();
        });
        yearSpinner.addChangeListener(e -> loadData());

        // 더블클릭 → 상세 (MouseListener)
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && table.getSelectedRow() >= 0) {
                    showDetail(rows.get(table.convertRowIndexToModel(table.getSelectedRow())));
                }
            }
        });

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
        JLabel title = new JLabel("내 근태");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 16f));
        p.add(title);
        p.add(new JLabel("   연도"));
        p.add(yearSpinner);
        p.add(new JLabel("월"));
        p.add(monthCombo);
        p.add(new JLabel("상태"));
        p.add(statusCombo);
        p.add(searchButton);
        return p;
    }

    private JScrollPane buildTable() {
        table.setRowHeight(24);
        table.setAutoCreateRowSorter(true);
        table.getTableHeader().setReorderingAllowed(false);
        table.setFillsViewportHeight(true);
        table.getColumnModel().getColumn(8).setCellRenderer(new ClockPanel.StatusRenderer());
        table.setToolTipText("행을 더블클릭하면 상세 내용을 볼 수 있습니다.");
        return new JScrollPane(table);
    }

    private JPanel buildSummary() {
        JPanel p = new JPanel(new GridLayout(1, 5, 8, 0));
        p.add(summaryBox("출근일수", daysValue));
        p.add(summaryBox("지각", lateValue));
        p.add(summaryBox("조퇴", earlyValue));
        p.add(summaryBox("휴가 / 결근", leaveValue));
        p.add(summaryBox("총 근무", totalValue));
        return p;
    }

    private static JLabel summaryValue() {
        JLabel l = new JLabel("-", SwingConstants.CENTER);
        l.setFont(l.getFont().deriveFont(Font.BOLD, 15f));
        return l;
    }

    private static JPanel summaryBox(String name, JLabel value) {
        JPanel box = new JPanel(new BorderLayout(0, 4));
        box.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0xDDDDDD)),
                BorderFactory.createEmptyBorder(8, 8, 8, 8)));
        JLabel n = new JLabel(name, SwingConstants.CENTER);
        n.setForeground(Color.GRAY);
        box.add(n, BorderLayout.NORTH);
        box.add(value, BorderLayout.CENTER);
        return box;
    }

    // ================================================================ 동작

    /** 선택한 연·월의 본인 근태를 조회해서 표와 요약을 다시 채운다 */
    public void loadData() {
        YearMonth ym = YearMonth.of((Integer) yearSpinner.getValue(), (Integer) monthCombo.getSelectedItem());
        String filter = (String) statusCombo.getSelectedItem();
        try {
            List<AttendanceRecord> list = dao.findMyMonthly(ym);

            model.setRowCount(0);
            rows.clear();
            int days = 0, late = 0, early = 0, leave = 0, absent = 0, work = 0, overtime = 0;
            for (AttendanceRecord r : list) {
                // 요약은 필터와 관계없이 한 달 전체 기준
                if (r.clockIn != null) days++;
                if (AttendanceDAO.LATE.equals(r.status)) late++;
                if (AttendanceDAO.EARLY_LEAVE.equals(r.status)) early++;
                if (AttendanceDAO.LEAVE.equals(r.status)) leave++;
                if (AttendanceDAO.ABSENT.equals(r.status)) absent++;
                work += r.workMinutes == null ? 0 : r.workMinutes;
                overtime += r.overtimeMinutes == null ? 0 : r.overtimeMinutes;

                String label = AttendanceDAO.statusLabel(r.status);
                if (!ALL.equals(filter) && !label.equals(filter)) continue;
                rows.add(r);
                model.addRow(new Object[]{
                        r.workDate + " (" + r.workDate.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.KOREAN) + ")",
                        r.scheduleName == null ? "-" : r.scheduleName,
                        r.clockIn == null ? "-" : r.clockIn.format(TIME_FMT),
                        r.clockOut == null ? "-" : r.clockOut.format(TIME_FMT),
                        r.clockIn == null || r.breakMinutes == null ? "-" : r.breakMinutes + "분",
                        AttendanceDAO.hhmm(r.workMinutes),
                        AttendanceDAO.hhmm(r.overtimeMinutes),
                        AttendanceDAO.hhmm(r.nightMinutes),
                        label
                });
            }
            daysValue.setText(days + "일");
            lateValue.setText(late + "회");
            lateValue.setForeground(late > 0 ? new Color(0xC62828) : null);
            earlyValue.setText(early + "회");
            leaveValue.setText(leave + "일 / " + absent + "일");
            totalValue.setText("<html><center>" + AttendanceDAO.hoursText(work)
                    + "<br><font size='-1' color='gray'>연장 " + AttendanceDAO.hoursText(overtime)
                    + "</font></center></html>");
        } catch (Exception ex) {
            String msg = ex instanceof java.sql.SQLException ? "DB 오류: " + ex.getMessage() : ex.getMessage();
            JOptionPane.showMessageDialog(this, msg, "내 근태", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void showDetail(AttendanceRecord r) {
        DateTimeFormatter full = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        String text = """
                근무일 : %s
                근무표 : %s
                출근   : %s
                퇴근   : %s
                휴게   : %s
                근무   : %s
                연장   : %s
                야간   : %s
                상태   : %s
                """.formatted(
                r.workDate,
                r.scheduleName == null ? "-" : r.scheduleName + " (" + r.scheduleStart + " ~ " + r.scheduleEnd + ")",
                r.clockIn == null ? "-" : r.clockIn.format(full),
                r.clockOut == null ? "-" : r.clockOut.format(full),
                r.breakMinutes == null ? "-" : r.breakMinutes + "분",
                r.workMinutes == null ? "-" : AttendanceDAO.hoursText(r.workMinutes),
                r.overtimeMinutes == null ? "-" : AttendanceDAO.hoursText(r.overtimeMinutes),
                r.nightMinutes == null ? "-" : AttendanceDAO.hoursText(r.nightMinutes),
                AttendanceDAO.statusLabel(r.status));
        JOptionPane.showMessageDialog(this, text, "근태 상세", JOptionPane.INFORMATION_MESSAGE);
    }
}
