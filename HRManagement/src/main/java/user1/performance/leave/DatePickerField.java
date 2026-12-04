package user1.performance.leave;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.ItemEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * 날짜 입력칸 + 달력 팝업 (외부 라이브러리 없이 Swing 만 사용).
 *
 * 입력칸이나 [달력] 버튼을 누르면 달력이 뜨고,
 * 위쪽 연도·월 JComboBox 와 ◀ ▶ 버튼으로 달을 옮긴 뒤 날짜를 클릭해서 고른다.
 *  - 일요일 빨강, 토요일 파랑, 오늘은 테두리, 선택한 날은 파란 배경
 *  - minDate 보다 이전 날짜는 눌리지 않음 (지난 날짜 신청 방지)
 *
 * 사용 예:
 *   DatePickerField start = new DatePickerField(LocalDate.now());
 *   start.setMinDate(LocalDate.now());
 *   start.addDateListener(d -> System.out.println(d));
 */
public class DatePickerField extends JPanel {

    private static final Color SELECTED_BG = new Color(0x1565C0);
    private static final Color SUNDAY = new Color(0xC62828);
    private static final Color SATURDAY = new Color(0x1565C0);

    private final JTextField text = new JTextField(14);
    private final JButton openButton = new JButton("달력");
    private final JPopupMenu popup = new JPopupMenu();
    private final List<Consumer<LocalDate>> listeners = new ArrayList<>();

    private LocalDate date;
    private LocalDate minDate;

    // 달력 팝업 안의 컴포넌트
    private final JComboBox<Integer> yearCombo = new JComboBox<>();
    private final JComboBox<String> monthCombo = new JComboBox<>();
    private final JPanel dayGrid = new JPanel(new GridLayout(0, 7, 2, 2));
    private YearMonth shownMonth;
    private boolean updatingCombos;

    public DatePickerField(LocalDate initial) {
        super(new BorderLayout(4, 0));
        this.date = initial;
        this.shownMonth = YearMonth.from(initial);

        text.setEditable(false);
        text.setBackground(Color.WHITE);
        text.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        text.setToolTipText("클릭해서 달력에서 날짜를 고르세요");
        openButton.setMargin(new Insets(2, 8, 2, 8));
        add(text, BorderLayout.CENTER);
        add(openButton, BorderLayout.EAST);

        popup.add(buildCalendar());

        // 입력칸 클릭(MouseListener) 또는 버튼 클릭(ActionListener) → 달력 열기
        text.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (isEnabled()) openPopup();
            }
        });
        openButton.addActionListener(e -> openPopup());

        refreshText();
    }

    // ================================================================ 공개 메서드

    public LocalDate getDate() {
        return date;
    }

    /** 날짜를 바꾸고, 실제로 바뀌었으면 리스너에 알린다 */
    public void setDate(LocalDate newDate) {
        if (newDate == null || newDate.equals(date)) return;
        date = newDate;
        refreshText();
        for (Consumer<LocalDate> l : listeners) l.accept(newDate);
    }

    /** 이 날짜보다 이전은 선택 불가 (null = 제한 없음) */
    public void setMinDate(LocalDate min) {
        this.minDate = min;
    }

    public void addDateListener(Consumer<LocalDate> listener) {
        listeners.add(listener);
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        text.setEnabled(enabled);
        openButton.setEnabled(enabled);
    }

    // ================================================================ 달력 UI

    private JPanel buildCalendar() {
        JPanel cal = new JPanel(new BorderLayout(0, 6));
        cal.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        // 위: ◀ [연도] [월] ▶
        JButton prev = smallButton("◀");
        JButton next = smallButton("▶");
        int thisYear = LocalDate.now().getYear();
        for (int y = thisYear - 1; y <= thisYear + 3; y++) yearCombo.addItem(y);
        for (int m = 1; m <= 12; m++) monthCombo.addItem(m + "월");

        JPanel head = new JPanel(new FlowLayout(FlowLayout.CENTER, 4, 0));
        head.add(prev);
        head.add(yearCombo);
        head.add(new JLabel("년"));
        head.add(monthCombo);
        head.add(next);
        cal.add(head, BorderLayout.NORTH);

        prev.addActionListener(e -> showMonth(shownMonth.minusMonths(1)));
        next.addActionListener(e -> showMonth(shownMonth.plusMonths(1)));
        // 연·월 콤보 변경(ItemListener) → 그 달로 이동
        yearCombo.addItemListener(e -> {
            if (!updatingCombos && e.getStateChange() == ItemEvent.SELECTED) {
                showMonth(YearMonth.of((Integer) yearCombo.getSelectedItem(), shownMonth.getMonthValue()));
            }
        });
        monthCombo.addItemListener(e -> {
            if (!updatingCombos && e.getStateChange() == ItemEvent.SELECTED) {
                showMonth(YearMonth.of(shownMonth.getYear(), monthCombo.getSelectedIndex() + 1));
            }
        });

        // 가운데: 요일 머리 + 날짜 버튼 (7칸 x 최대 7줄)
        dayGrid.setPreferredSize(new Dimension(300, 210));
        cal.add(dayGrid, BorderLayout.CENTER);

        // 아래: [오늘]
        JButton todayButton = smallButton("오늘");
        todayButton.addActionListener(e -> pick(LocalDate.now()));
        JPanel foot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        foot.add(todayButton);
        cal.add(foot, BorderLayout.SOUTH);
        return cal;
    }

    private void openPopup() {
        showMonth(YearMonth.from(date));
        popup.show(this, 0, getHeight());
    }

    /** ym 달의 달력을 다시 그린다 */
    private void showMonth(YearMonth ym) {
        // 콤보 범위 밖 연도로 가면 막기
        int minYear = yearCombo.getItemAt(0), maxYear = yearCombo.getItemAt(yearCombo.getItemCount() - 1);
        if (ym.getYear() < minYear || ym.getYear() > maxYear) return;
        shownMonth = ym;

        updatingCombos = true;
        yearCombo.setSelectedItem(ym.getYear());
        monthCombo.setSelectedIndex(ym.getMonthValue() - 1);
        updatingCombos = false;

        dayGrid.removeAll();
        // 요일 머리 (일 ~ 토)
        DayOfWeek[] order = {DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY};
        for (DayOfWeek d : order) {
            JLabel h = new JLabel(d.getDisplayName(TextStyle.SHORT, Locale.KOREAN), SwingConstants.CENTER);
            h.setFont(h.getFont().deriveFont(Font.BOLD));
            if (d == DayOfWeek.SUNDAY) h.setForeground(SUNDAY);
            if (d == DayOfWeek.SATURDAY) h.setForeground(SATURDAY);
            dayGrid.add(h);
        }
        // 1일 앞의 빈칸 (일요일 시작 기준)
        int blanks = ym.atDay(1).getDayOfWeek().getValue() % 7;
        for (int i = 0; i < blanks; i++) dayGrid.add(new JLabel());

        LocalDate today = LocalDate.now();
        for (int day = 1; day <= ym.lengthOfMonth(); day++) {
            LocalDate d = ym.atDay(day);
            JButton b = smallButton(String.valueOf(day));
            b.setFocusPainted(false);
            if (d.getDayOfWeek() == DayOfWeek.SUNDAY) b.setForeground(SUNDAY);
            if (d.getDayOfWeek() == DayOfWeek.SATURDAY) b.setForeground(SATURDAY);
            if (d.equals(today)) {
                b.setFont(b.getFont().deriveFont(Font.BOLD));
                b.setBorder(BorderFactory.createLineBorder(SELECTED_BG, 2));
            }
            if (d.equals(date)) {
                b.setBackground(SELECTED_BG);
                b.setForeground(Color.WHITE);
                b.setOpaque(true);
                b.setContentAreaFilled(true);
            }
            if (minDate != null && d.isBefore(minDate)) {
                b.setEnabled(false);
            }
            b.addActionListener(e -> pick(d));
            dayGrid.add(b);
        }
        dayGrid.revalidate();
        dayGrid.repaint();
        popup.pack();
    }

    private void pick(LocalDate d) {
        if (minDate != null && d.isBefore(minDate)) return;
        popup.setVisible(false);
        setDate(d);
    }

    private void refreshText() {
        text.setText(date + " (" + date.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.KOREAN) + ")");
    }

    private static JButton smallButton(String label) {
        JButton b = new JButton(label);
        b.setMargin(new Insets(1, 2, 1, 2));
        return b;
    }
}
