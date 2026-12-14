package user1.performance.attendance;

import user1.performance.attendance.AttendanceDAO.AttendanceRecord;
import user1.performance.attendance.AttendanceDAO.Schedule;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.Timer;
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
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;

/**
 * USR-03 출퇴근 화면 (UserMainFrame 의 CardLayout 카드).
 *
 * 레이아웃: BorderLayout
 *   NORTH  : GridLayout(1x2) [ 큰 시계 + 출근/퇴근 버튼 | 오늘 근무 정보 + 이번 달 근무시간 JProgressBar ]
 *   CENTER : 이번 주 출퇴근 기록 JTable (상태별 색상 렌더러)
 *
 * 처리 흐름
 *   1. 표시 시 오늘 기록 조회 (employee_id = Session.employeeId AND work_date = CURDATE())
 *   2. 기록 없음 → 출근만 활성 / 출근만 있음 → 퇴근만 활성 / LEAVE → 둘 다 비활성("휴가일")
 *   3. 오늘 근무표 = is_active AND CURDATE() BETWEEN effective_from AND IFNULL(effective_to,'9999-12-31')
 *   4. 출근 INSERT (SCHEDULED 행이 있으면 UPDATE), 5. 퇴근 UPDATE (AttendanceCalculator)
 *   처리 후 이번 주 표 다시 조회.
 */
public class ClockPanel extends JPanel {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final DateTimeFormatter HM_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter MD_FMT = DateTimeFormatter.ofPattern("MM-dd");

    private final AttendanceDAO dao = new AttendanceDAO();

    // 시계 영역
    private final JLabel dateLabel = new JLabel("", SwingConstants.CENTER);
    private final JLabel clockLabel = new JLabel("00:00:00", SwingConstants.CENTER);
    private final JButton clockInButton = new JButton("출근");
    private final JButton clockOutButton = new JButton("퇴근");
    private final Timer clockTimer;
    private LocalDate shownDate = LocalDate.now();

    // 오늘 근무 정보
    private final JLabel scheduleValue = new JLabel("-");
    private final JLabel breakValue = new JLabel("-");
    private final JLabel inValue = new JLabel("-");
    private final JLabel outValue = new JLabel("-");
    private final JLabel expectedValue = new JLabel("-");
    private final JLabel monthLabel = new JLabel("이번 달 근무시간");
    private final JProgressBar monthBar = new JProgressBar(0, 100);

    // 이번 주 기록
    private final DefaultTableModel weekModel = new DefaultTableModel(
            new String[]{"일자", "출근", "퇴근", "휴게", "근무", "연장", "야간", "상태"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable weekTable = new JTable(weekModel);

    public ClockPanel() {
        setLayout(new BorderLayout(10, 10));
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        JPanel top = new JPanel(new GridLayout(1, 2, 12, 0));
        top.add(buildClockCard());
        top.add(buildInfoCard());
        add(top, BorderLayout.NORTH);
        add(buildWeekCard(), BorderLayout.CENTER);

        // javax.swing.Timer 로 1초마다 시계 갱신 (EDT 에서 실행됨)
        clockTimer = new Timer(1000, e -> tick());
        tick();

        clockInButton.addActionListener(e -> onClockIn());
        clockOutButton.addActionListener(e -> onClockOut());

        // CardLayout 으로 이 카드가 다시 보일 때마다 최신 데이터로 갱신
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                refresh();
            }
        });
        refresh();
    }

    // ================================================================ UI 구성

    private JPanel buildClockCard() {
        JPanel card = new JPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0xDDDDDD)),
                BorderFactory.createEmptyBorder(16, 16, 16, 16)));

        dateLabel.setForeground(Color.GRAY);
        clockLabel.setFont(clockLabel.getFont().deriveFont(Font.BOLD, 44f));
        dateLabel.setAlignmentX(CENTER_ALIGNMENT);
        clockLabel.setAlignmentX(CENTER_ALIGNMENT);

        Dimension btnSize = new Dimension(130, 44);
        clockInButton.setPreferredSize(btnSize);
        clockOutButton.setPreferredSize(btnSize);
        clockInButton.setFont(clockInButton.getFont().deriveFont(Font.BOLD, 15f));
        clockOutButton.setFont(clockOutButton.getFont().deriveFont(Font.BOLD, 15f));

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 0));
        buttons.setOpaque(false);
        buttons.add(clockInButton);
        buttons.add(clockOutButton);

        JLabel hint = new JLabel("출근은 하루 1번만 기록됩니다.", SwingConstants.CENTER);
        hint.setForeground(Color.GRAY);
        hint.setFont(hint.getFont().deriveFont(11f));
        hint.setAlignmentX(CENTER_ALIGNMENT);

        card.add(dateLabel);
        card.add(Box.createVerticalStrut(6));
        card.add(clockLabel);
        card.add(Box.createVerticalStrut(14));
        card.add(buttons);
        card.add(Box.createVerticalStrut(10));
        card.add(hint);
        return card;
    }

    private JPanel buildInfoCard() {
        JPanel card = new JPanel(new BorderLayout(0, 10));
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0xDDDDDD)),
                BorderFactory.createEmptyBorder(12, 12, 12, 12)));

        JLabel title = new JLabel("오늘 근무 정보");
        title.setFont(title.getFont().deriveFont(Font.BOLD));
        card.add(title, BorderLayout.NORTH);

        JPanel grid = new JPanel(new GridBagLayout());
        String[] names = {"근무표", "기본 휴게", "출근", "퇴근", "예상 근무"};
        JLabel[] values = {scheduleValue, breakValue, inValue, outValue, expectedValue};
        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(3, 0, 3, 8);
        for (int i = 0; i < names.length; i++) {
            c.gridy = i;
            c.gridx = 0;
            c.weightx = 0;
            JLabel name = new JLabel(names[i]);
            name.setFont(name.getFont().deriveFont(Font.BOLD));
            name.setPreferredSize(new Dimension(80, 22));
            grid.add(name, c);
            c.gridx = 1;
            c.weightx = 1;
            grid.add(values[i], c);
        }
        card.add(grid, BorderLayout.CENTER);

        JPanel month = new JPanel(new BorderLayout(0, 4));
        monthBar.setStringPainted(true);
        month.add(monthLabel, BorderLayout.NORTH);
        month.add(monthBar, BorderLayout.CENTER);
        card.add(month, BorderLayout.SOUTH);
        return card;
    }

    private JPanel buildWeekCard() {
        JPanel card = new JPanel(new BorderLayout(0, 6));
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0xDDDDDD)),
                BorderFactory.createEmptyBorder(10, 10, 10, 10)));
        JLabel title = new JLabel("이번 주 출퇴근 기록");
        title.setFont(title.getFont().deriveFont(Font.BOLD));
        card.add(title, BorderLayout.NORTH);

        weekTable.setRowHeight(24);
        weekTable.getTableHeader().setReorderingAllowed(false);
        weekTable.setFillsViewportHeight(true);
        weekTable.getColumnModel().getColumn(7).setCellRenderer(new StatusRenderer());
        card.add(new JScrollPane(weekTable), BorderLayout.CENTER);
        return card;
    }

    // ================================================================ 동작

    private void tick() {
        LocalDateTime now = LocalDateTime.now();
        clockLabel.setText(now.format(TIME_FMT));
        LocalDate today = now.toLocalDate();
        dateLabel.setText(today + " (" + dayName(today.getDayOfWeek()) + ")");
        if (!today.equals(shownDate)) {   // 자정이 지나면 새 날짜 기준으로 다시 조회
            shownDate = today;
            refresh();
        }
    }

    /** 오늘 기록 / 근무표 / 이번 주 기록 / 이번 달 근무시간을 다시 조회 */
    public void refresh() {
        try {
            Schedule sch = dao.findTodaySchedule();
            AttendanceRecord today = dao.findMyToday();
            showTodayInfo(sch, today);
            updateButtons(sch, today);
            loadWeek();
            loadMonth(sch);
        } catch (Exception ex) {
            showError(ex);
        }
    }

    private void onClockIn() {
        try {
            dao.clockIn();
            refresh();   // DB 저장 성공 후에만 화면 갱신
        } catch (Exception ex) {
            showError(ex);
            refresh();
        }
    }

    private void onClockOut() {
        int answer = JOptionPane.showConfirmDialog(this,
                "지금 퇴근 처리할까요?\n퇴근 후에는 다시 수정할 수 없습니다.",
                "퇴근", JOptionPane.YES_NO_OPTION);
        if (answer != JOptionPane.YES_OPTION) return;
        try {
            dao.clockOut();
            refresh();
        } catch (Exception ex) {
            showError(ex);
            refresh();
        }
    }

    private void showTodayInfo(Schedule sch, AttendanceRecord r) {
        // 오늘 기록이 있으면 그 기록의 근무표, 없으면 오늘 적용 근무표
        if (r != null && r.scheduleName != null) {
            scheduleValue.setText(r.scheduleName + " (" + r.scheduleStart + " ~ " + r.scheduleEnd + ")");
        } else {
            scheduleValue.setText(sch == null ? "오늘 적용 근무표 없음" : sch.toString());
        }
        breakValue.setText(sch == null ? "-" : sch.breakMinutes + "분");
        expectedValue.setText(sch == null ? "-" : AttendanceDAO.hoursText(
                AttendanceCalculator.scheduledWorkMinutes(sch.startTime, sch.endTime, sch.breakMinutes)));

        if (r == null || r.clockIn == null) {
            inValue.setText(r != null && AttendanceDAO.LEAVE.equals(r.status) ? "휴가" : "-");
            outValue.setText("-");
            return;
        }
        String inStatus = AttendanceDAO.LATE.equals(r.status) ? "지각" : "정상";
        if (r.clockOut != null && AttendanceDAO.EARLY_LEAVE.equals(r.status)) inStatus = "";
        inValue.setText(r.clockIn.format(TIME_FMT) + "  " + inStatus);
        outValue.setText(r.clockOut == null ? "-"
                : r.clockOut.format(TIME_FMT) + "  " + AttendanceDAO.statusLabel(r.status)
                + " · 근무 " + AttendanceDAO.hoursText(r.workMinutes == null ? 0 : r.workMinutes));
    }

    /** 상태에 따라 버튼 setEnabled */
    private void updateButtons(Schedule sch, AttendanceRecord r) {
        clockInButton.setText("출근");
        clockOutButton.setText("퇴근");

        if (r == null || (AttendanceDAO.SCHEDULED.equals(r.status) && r.clockIn == null)) {
            // 기록 없음(또는 관리자가 만든 예정 행) → 출근만 활성
            clockInButton.setEnabled(sch != null);
            clockOutButton.setEnabled(false);
        } else if (AttendanceDAO.LEAVE.equals(r.status)) {
            clockInButton.setText("휴가일");
            clockInButton.setEnabled(false);
            clockOutButton.setEnabled(false);
        } else if (r.clockIn != null && r.clockOut == null) {
            // 출근만 있음 → 퇴근만 활성
            clockInButton.setText("출근 완료 ✓");
            clockInButton.setEnabled(false);
            clockOutButton.setEnabled(true);
        } else {
            // 퇴근까지 완료 또는 결근 처리됨
            clockInButton.setText(r.clockIn != null ? "출근 완료 ✓" : AttendanceDAO.statusLabel(r.status));
            clockOutButton.setText(r.clockOut != null ? "퇴근 완료 ✓" : "퇴근");
            clockInButton.setEnabled(false);
            clockOutButton.setEnabled(false);
        }
    }

    private void loadWeek() throws Exception {
        List<AttendanceRecord> list = dao.findMyWeek(LocalDate.now());
        weekModel.setRowCount(0);
        for (AttendanceRecord r : list) {
            weekModel.addRow(new Object[]{
                    r.workDate.format(MD_FMT) + " (" + dayName(r.workDate.getDayOfWeek()) + ")",
                    r.clockIn == null ? "-" : r.clockIn.format(HM_FMT),
                    r.clockOut == null ? "-" : r.clockOut.format(HM_FMT),
                    r.clockIn == null || r.breakMinutes == null ? "-" : String.valueOf(r.breakMinutes),
                    AttendanceDAO.hhmm(r.workMinutes),
                    AttendanceDAO.hhmm(r.overtimeMinutes),
                    AttendanceDAO.hhmm(r.nightMinutes),
                    AttendanceDAO.statusLabel(r.status)
            });
        }
    }

    /** 이번 달 근무시간 / 기준(평일 수 × 근무표 기준 근무) */
    private void loadMonth(Schedule sch) throws Exception {
        YearMonth ym = YearMonth.now();
        int worked = dao.sumMyWorkMinutes(ym);
        int perDay = sch == null ? 8 * 60
                : AttendanceCalculator.scheduledWorkMinutes(sch.startTime, sch.endTime, sch.breakMinutes);
        int standard = weekdays(ym) * perDay;

        monthBar.setMaximum(Math.max(1, standard));
        monthBar.setValue(Math.min(worked, standard));
        monthBar.setString(worked / 60 + "h / " + standard / 60 + "h");
        monthLabel.setText("이번 달 근무시간 " + worked / 60 + "h / 기준 " + standard / 60 + "h");
    }

    private static int weekdays(YearMonth ym) {
        int n = 0;
        for (int d = 1; d <= ym.lengthOfMonth(); d++) {
            DayOfWeek w = ym.atDay(d).getDayOfWeek();
            if (w != DayOfWeek.SATURDAY && w != DayOfWeek.SUNDAY) n++;
        }
        return n;
    }

    private static String dayName(DayOfWeek d) {
        return d.getDisplayName(TextStyle.SHORT, Locale.KOREAN);
    }

    private void showError(Exception ex) {
        String msg = ex.getMessage() == null ? ex.toString() : ex.getMessage();
        if (ex instanceof java.sql.SQLException) msg = "DB 오류: " + msg;
        JOptionPane.showMessageDialog(this, msg, "출퇴근", JOptionPane.WARNING_MESSAGE);
    }

    // 화면이 프레임에 붙어 있을 때만 Timer 동작 (로그아웃 시 정리)
    @Override
    public void addNotify() {
        super.addNotify();
        clockTimer.start();
    }

    @Override
    public void removeNotify() {
        clockTimer.stop();
        super.removeNotify();
    }

    /** 상태별 색상 렌더러 */
    static class StatusRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            setHorizontalAlignment(CENTER);
            setFont(getFont().deriveFont(Font.PLAIN));
            if (!isSelected) {
                String s = value == null ? "" : value.toString();
                switch (s) {
                    case "지각", "결근" -> {
                        setForeground(new Color(0xC62828));
                        setFont(getFont().deriveFont(Font.BOLD));
                    }
                    case "조퇴" -> setForeground(new Color(0xE65100));
                    case "휴가" -> setForeground(new Color(0x1565C0));
                    case "예정" -> setForeground(Color.LIGHT_GRAY);
                    default -> setForeground(Color.DARK_GRAY);
                }
            }
            return this;
        }
    }
}
