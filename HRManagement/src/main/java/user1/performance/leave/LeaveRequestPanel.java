package user1.performance.leave;

import user1.performance.leave.LeaveDAO.Balance;
import user1.performance.leave.LeaveDAO.LeaveType;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Color;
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
import java.time.LocalDate;
import java.util.List;

/**
 * USR-05 휴가 신청 (UserMainFrame 의 CardLayout 카드).
 *
 * 레이아웃: BorderLayout + GridLayout(1x2)
 *   왼쪽  : GridBagLayout 신청 폼 [휴가 유형 JComboBox(leave_types), 시작일·종료일 DatePickerField(달력 팝업, 연·월 선택),
 *           사용 일수, 사유 JTextArea(글자 수 표시), 신청/초기화 버튼]
 *   오른쪽: 올해 유형별 잔여 JTable
 *
 * 처리: 신청 → LeaveDAO.insertRequest (status = PENDING) 성공 후에만 폼 초기화·잔여 표 갱신
 */
public class LeaveRequestPanel extends JPanel {

    private final LeaveDAO dao = new LeaveDAO();

    private final JComboBox<LeaveType> typeCombo = new JComboBox<>();
    private final DataPickerField startPicker = new DataPickerField(LocalDate.now());
    private final DataPickerField endPicker = new DataPickerField(LocalDate.now());
    private final JLabel daysLabel = new JLabel("1일");
    private final JLabel remainLabel = new JLabel("-");
    private final JTextArea reasonArea = new JTextArea(5, 24);
    private final JLabel counterLabel = new JLabel("0 / " + LeaveDAO.REASON_MAX);
    private final JButton submitButton = new JButton("신청");
    private final JButton resetButton = new JButton("초기화");

    private final DefaultTableModel balanceModel = new DefaultTableModel(
            new String[]{"휴가 유형", "연 한도", "사용(승인)", "대기", "잔여"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private List<Balance> balances = List.of();

    public LeaveRequestPanel() {
        setLayout(new BorderLayout(10, 10));
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        JLabel title = new JLabel("휴가 신청");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 16f));
        add(title, BorderLayout.NORTH);

        JPanel body = new JPanel(new GridLayout(1, 2, 12, 0));
        body.add(buildForm());
        body.add(buildBalance());
        add(body, BorderLayout.CENTER);

        // 이벤트
        typeCombo.addItemListener(e -> {
            if (e.getStateChange() == ItemEvent.SELECTED) updateRemain();
        });
        // 지난 날짜는 달력에서 고를 수 없게
        startPicker.setMinDate(LocalDate.now());
        endPicker.setMinDate(LocalDate.now());
        startPicker.addDateListener(d -> {
            // 종료일은 시작일 이후만 고를 수 있게, 시작일을 종료일 뒤로 옮기면 종료일도 같이 이동
            endPicker.setMinDate(d);
            if (endPicker.getDate().isBefore(d)) endPicker.setDate(d);
            updateDays();
        });
        endPicker.addDateListener(d -> updateDays());
        reasonArea.addKeyListener(new KeyAdapter() {
            @Override
            public void keyTyped(KeyEvent e) {
                // 최대 글자 수를 넘으면 입력 막기
                if (reasonArea.getText().length() >= LeaveDAO.REASON_MAX
                        && !Character.isISOControl(e.getKeyChar())
                        && reasonArea.getSelectedText() == null) {
                    e.consume();
                }
            }

            @Override
            public void keyReleased(KeyEvent e) {
                updateCounter();
            }
        });
        submitButton.addActionListener(e -> onSubmit());
        resetButton.addActionListener(e -> resetForm());

        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                reload();
            }
        });
        reload();
    }

    // ================================================================ UI

    private JPanel buildForm() {
        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder("신청서"),
                BorderFactory.createEmptyBorder(6, 8, 8, 8)));
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(5, 4, 5, 4);
        c.anchor = GridBagConstraints.WEST;
        c.fill = GridBagConstraints.HORIZONTAL;

        int y = 0;
        addRow(form, c, y++, "휴가 유형", typeCombo);
        addRow(form, c, y++, "잔여", remainLabel);
        addRow(form, c, y++, "시작일", startPicker);
        addRow(form, c, y++, "종료일", endPicker);
        daysLabel.setFont(daysLabel.getFont().deriveFont(Font.BOLD));
        addRow(form, c, y++, "사용 일수", daysLabel);

        reasonArea.setLineWrap(true);
        reasonArea.setWrapStyleWord(true);
        JPanel reasonBox = new JPanel(new BorderLayout(0, 2));
        reasonBox.add(new JScrollPane(reasonArea), BorderLayout.CENTER);
        counterLabel.setForeground(Color.GRAY);
        counterLabel.setHorizontalAlignment(JLabel.RIGHT);
        reasonBox.add(counterLabel, BorderLayout.SOUTH);
        c.weighty = 1;
        c.fill = GridBagConstraints.BOTH;
        addRow(form, c, y++, "사유", reasonBox);

        c.weighty = 0;
        c.fill = GridBagConstraints.NONE;
        c.anchor = GridBagConstraints.EAST;
        c.gridx = 0;
        c.gridy = y;
        c.gridwidth = 2;
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        buttons.add(resetButton);
        buttons.add(submitButton);
        form.add(buttons, c);

        JLabel note = new JLabel("주말은 사용 일수에서 빠집니다. 신청 후 관리자 승인 전까지 '대기' 상태입니다.");
        note.setForeground(Color.GRAY);
        note.setFont(note.getFont().deriveFont(11f));
        c.gridy = y + 1;
        c.anchor = GridBagConstraints.WEST;
        form.add(note, c);
        return form;
    }

    private static void addRow(JPanel p, GridBagConstraints c, int y, String name, java.awt.Component comp) {
        c.gridy = y;
        c.gridx = 0;
        c.gridwidth = 1;
        c.weightx = 0;
        JLabel l = new JLabel(name);
        l.setFont(l.getFont().deriveFont(Font.BOLD));
        GridBagConstraints lc = (GridBagConstraints) c.clone();
        lc.fill = GridBagConstraints.NONE;
        lc.anchor = GridBagConstraints.NORTHWEST;
        p.add(l, lc);
        c.gridx = 1;
        c.weightx = 1;
        p.add(comp, c);
    }

    private JPanel buildBalance() {
        JPanel p = new JPanel(new BorderLayout());
        p.setBorder(BorderFactory.createTitledBorder("올해 휴가 현황"));
        JTable t = new JTable(balanceModel);
        t.setRowHeight(24);
        t.getTableHeader().setReorderingAllowed(false);
        t.setFillsViewportHeight(true);
        // 표에서 유형을 클릭하면 신청 폼의 유형도 바뀜 (MouseListener)
        t.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                int row = t.getSelectedRow();
                if (row >= 0 && row < balances.size()) {
                    int id = balances.get(row).type.leaveTypeId;
                    for (int i = 0; i < typeCombo.getItemCount(); i++) {
                        if (typeCombo.getItemAt(i).leaveTypeId == id) typeCombo.setSelectedIndex(i);
                    }
                }
            }
        });
        p.add(new JScrollPane(t), BorderLayout.CENTER);
        return p;
    }


    // ================================================================ 동작

    /** 휴가 유형(DB)과 잔여 현황을 다시 조회 */
    public void reload() {
        try {
            Object selected = typeCombo.getSelectedItem();
            int selectedId = selected == null ? -1 : ((LeaveType) selected).leaveTypeId;
            typeCombo.removeAllItems();
            for (LeaveType t : dao.findActiveTypes()) {
                typeCombo.addItem(t);
                if (t.leaveTypeId == selectedId) typeCombo.setSelectedItem(t);
            }
            loadBalances();
            updateDays();
        } catch (Exception ex) {
            showError(ex);
        }
    }

    private void loadBalances() throws Exception {
        balances = dao.findMyBalances(LocalDate.now().getYear());
        balanceModel.setRowCount(0);
        for (Balance b : balances) {
            Integer remain = b.remaining();
            balanceModel.addRow(new Object[]{
                    b.type.leaveName,
                    b.type.annualLimit == null ? "제한 없음" : b.type.annualLimit + "일",
                    b.approvedDays + "일",
                    b.pendingDays + "일",
                    remain == null ? "-" : remain + "일"
            });
        }
        updateRemain();
    }

    private void updateRemain() {
        LeaveType t = (LeaveType) typeCombo.getSelectedItem();
        if (t == null) {
            remainLabel.setText("-");
            return;
        }
        for (Balance b : balances) {
            if (b.type.leaveTypeId == t.leaveTypeId) {
                Integer r = b.remaining();
                remainLabel.setText(r == null ? "한도 없음" : r + "일 남음 (연 " + t.annualLimit + "일, 대기 " + b.pendingDays + "일 포함 차감)");
                return;
            }
        }
        remainLabel.setText("-");
    }

    private void updateDays() {
        int days = LeaveDAO.countDays(startPicker.getDate(), endPicker.getDate());
        daysLabel.setText(days + "일");
        daysLabel.setForeground(days == 0 ? new Color(0xC62828) : null);
    }

    private void updateCounter() {
        int len = reasonArea.getText().length();
        counterLabel.setText(len + " / " + LeaveDAO.REASON_MAX);
        counterLabel.setForeground(len > LeaveDAO.REASON_MAX ? new Color(0xC62828) : Color.GRAY);
    }

    private void onSubmit() {
        LeaveType t = (LeaveType) typeCombo.getSelectedItem();
        if (t == null) {
            JOptionPane.showMessageDialog(this, "휴가 유형을 선택하세요.");
            return;
        }
        LocalDate start = startPicker.getDate(), end = endPicker.getDate();
        int days = LeaveDAO.countDays(start, end);
        int answer = JOptionPane.showConfirmDialog(this,
                String.format("%s  %s ~ %s (%d일)\n신청할까요?", t.leaveName, start, end, days),
                "휴가 신청", JOptionPane.YES_NO_OPTION);
        if (answer != JOptionPane.YES_OPTION) return;
        try {
            dao.insertRequest(t.leaveTypeId, start, end, reasonArea.getText());
            // DB 저장 성공 후에만 화면 갱신
            JOptionPane.showMessageDialog(this, "신청했습니다. 승인 결과는 '휴가 내역'에서 확인하세요.");
            resetForm();
            loadBalances();
        } catch (Exception ex) {
            showError(ex);
        }
    }

    private void resetForm() {
        LocalDate today = LocalDate.now();
        startPicker.setDate(today);
        endPicker.setMinDate(today);
        endPicker.setDate(today);
        reasonArea.setText("");
        updateCounter();
        updateDays();
    }


    private void showError(Exception ex) {
        String msg = ex instanceof java.sql.SQLException ? "DB 오류: " + ex.getMessage() : ex.getMessage();
        JOptionPane.showMessageDialog(this, msg, "휴가 신청", JOptionPane.WARNING_MESSAGE);
    }
}
