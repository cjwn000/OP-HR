package hr.admin;

import hr.common.ScreenPanel;
import hr.dao.WorkScheduleDAO;
import hr.dto.WorkScheduleDTO;
import javax.swing.*;
import java.awt.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import javax.swing.table.DefaultTableModel;
import java.time.format.DateTimeParseException;
import java.util.List;

/** 직원별 월간 근무표와 근무유형을 관리한다. */
public class WorkSchedulePanel extends ScreenPanel {
    private final WorkScheduleDAO dao = new WorkScheduleDAO();
    private final JTextField keyword = new JTextField(14);
    private final JTable list = table("ID", "근무유형명", "시작", "종료", "휴게(분)", "적용 시작", "적용 종료", "상태", "참조 근태 건수");
    private final JButton edit = new JButton("수정");
    private final JButton toggle = new JButton("활성 상태 변경");
    private final JButton delete = new JButton("삭제");
    private List<WorkScheduleDTO> items = List.of();

    private final JTextField month = new JTextField(YearMonth.now().toString(), 8);
    private final JTextField employeeKeyword = new JTextField(14);
    private final JTable calendar = new JTable();
    private final List<Integer> ids = new ArrayList<>();
    private final JComboBox<WorkScheduleDTO> schedules = new JComboBox<>();
    private YearMonth loadedMonth;
    private JDialog typeDialog;

    public WorkSchedulePanel() {
        super("월간 근무표");
        JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton previous = new JButton("이전 달");
        JButton next = new JButton("다음 달");
        JButton query = new JButton("조회");
        filters.add(previous); filters.add(new JLabel("연월")); filters.add(month); filters.add(next);
        filters.add(new JLabel("이름 / 사번")); filters.add(employeeKeyword); filters.add(query);
        JButton manage = new JButton("근무유형 관리");
        JPanel top = new JPanel(new BorderLayout());
        top.add(filters, BorderLayout.CENTER);
        top.add(manage, BorderLayout.EAST);
        calendar.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        calendar.setCellSelectionEnabled(true);
        calendar.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        calendar.getTableHeader().setReorderingAllowed(false);
        schedules.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean selected, boolean focus) {
                return super.getListCellRendererComponent(l, v instanceof WorkScheduleDTO w ? w.name() : v, i, selected, focus);
            }
        });
        JButton assign = new JButton("선택 날짜 배정");
        JButton remove = new JButton("배정 삭제");
        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.LEFT));
        bottom.add(new JLabel("근무유형")); bottom.add(schedules); bottom.add(assign); bottom.add(remove);
        body.add(top, BorderLayout.NORTH);
        body.add(new JScrollPane(calendar), BorderLayout.CENTER);
        body.add(bottom, BorderLayout.SOUTH);
        query.addActionListener(e -> act(this::refresh));
        month.addActionListener(e -> act(this::refresh));
        employeeKeyword.addActionListener(e -> act(this::refresh));
        previous.addActionListener(e -> act(() -> moveMonth(-1)));
        next.addActionListener(e -> act(() -> moveMonth(1)));
        manage.addActionListener(e -> act(this::showTypes));
        assign.addActionListener(e -> act(this::assignSelected));
        remove.addActionListener(e -> act(this::deleteAssignment));
        delete.addActionListener(e -> typeAct(this::deleteType));
        keyword.addActionListener(e -> typeAct(this::search));
        edit.addActionListener(e -> typeAct(() -> { if (selected() != null) form(selected()); }));
        toggle.addActionListener(e -> typeAct(this::changeActive));
        list.getSelectionModel().addListSelectionListener(e -> buttons());
        buttons();
    }

    private void moveMonth(int amount) throws Exception {
        month.setText(YearMonth.parse(month.getText().strip()).plusMonths(amount).toString());
        refresh();
    }

    @Override
    public void refresh() throws Exception {
        YearMonth ym = YearMonth.parse(month.getText().strip());
        var records = dao.findMonth(ym, employeeKeyword.getText());
        var types = dao.findAll("");
        String[] columns = new String[ym.lengthOfMonth() + 2];
        columns[0] = "사번"; columns[1] = "이름";
        for (int d = 1; d <= ym.lengthOfMonth(); d++) {
            columns[d + 1] = d + " " + ym.atDay(d).getDayOfWeek().getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.KOREAN);
        }
        DefaultTableModel model = new DefaultTableModel(columns, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        ids.clear();
        for (var item : records) {
            int row = ids.indexOf(item.employeeId());
            if (row < 0) {
                row = ids.size(); ids.add(item.employeeId());
                Object[] values = new Object[columns.length];
                values[0] = item.employeeNo(); values[1] = item.name(); model.addRow(values);
            }
            if (item.date() != null) model.setValueAt(item.scheduleName(), row, item.date().getDayOfMonth() + 1);
        }
        calendar.setModel(model);
        calendar.getTableHeader().setReorderingAllowed(false);
        for (int c = 0; c < columns.length; c++) calendar.getColumnModel().getColumn(c).setPreferredWidth(c < 2 ? 100 : 80);
        schedules.removeAllItems();
        for (WorkScheduleDTO item : types) if (item.active()) schedules.addItem(item);
        loadedMonth = ym;
        message.setText(ym + " / 직원 " + ids.size() + "명");
    }

    private void assignSelected() throws Exception {
        int r = calendar.getSelectedRow(), c = calendar.getSelectedColumn();
        if (r < 0 || c < 2 || calendar.getValueAt(r, c) != null)
            throw new IllegalArgumentException("배정되지 않은 날짜를 선택하세요.");
        if (!YearMonth.parse(month.getText().strip()).equals(loadedMonth))
            throw new IllegalArgumentException("연월을 다시 조회하세요.");
        WorkScheduleDTO w = (WorkScheduleDTO) schedules.getSelectedItem();
        if (w == null) throw new IllegalArgumentException("근무유형을 선택하세요.");
        dao.assign(ids.get(r), w.id(), loadedMonth.atDay(c - 1));
        refresh();
    }

    private void deleteAssignment() throws Exception {
        int r = calendar.getSelectedRow(), c = calendar.getSelectedColumn();
        if (r < 0 || c < 2 || calendar.getValueAt(r, c) == null)
            throw new IllegalArgumentException("배정된 날짜를 선택하세요.");
        if (!YearMonth.parse(month.getText().strip()).equals(loadedMonth))
            throw new IllegalArgumentException("연월을 다시 조회하세요.");
        LocalDate day = loadedMonth.atDay(c - 1);
        if (JOptionPane.showConfirmDialog(this, calendar.getValueAt(r, 1) + " 직원의 " + day +
                " 근무 배정을 삭제할까요?", "배정 삭제", JOptionPane.YES_NO_OPTION)
                != JOptionPane.YES_OPTION) return;
        dao.deleteAssignment(ids.get(r), day);
        refresh();
        message.setText("근무 배정을 삭제했습니다.");
    }

    private void showTypes() throws Exception {
        typeDialog = new JDialog(SwingUtilities.getWindowAncestor(this), "근무유형 관리", Dialog.ModalityType.APPLICATION_MODAL);
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(new JLabel("근무유형명")); top.add(keyword);
        JButton query = new JButton("검색"); top.add(query);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton add = new JButton("신규 등록");
        buttons.add(add); buttons.add(edit); buttons.add(toggle); buttons.add(delete);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        typeDialog.add(top, BorderLayout.NORTH);
        typeDialog.add(new JScrollPane(list), BorderLayout.CENTER);
        typeDialog.add(buttons, BorderLayout.SOUTH);
        query.addActionListener(e -> typeAct(this::search));
        add.addActionListener(e -> typeAct(() -> form(null)));
        search();
        typeDialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        typeDialog.setSize(950, 450); typeDialog.setLocationRelativeTo(this);
        typeDialog.setVisible(true);
        refresh();
    }

    private void typeAct(Task task) {
        try { task.run(); }
        catch (Exception e) { JOptionPane.showMessageDialog(typeDialog, e.getMessage()); }
    }

    private void search() throws Exception {
        items = dao.findAll(keyword.getText());
        java.util.ArrayList<Object[]> rows = new java.util.ArrayList<>();
        for (WorkScheduleDTO item : items) rows.add(new Object[]{item.id(), item.name(),
                item.start(), item.end(), item.breakMinutes(), item.effectiveFrom(),
                item.effectiveTo(), item.active() ? "활성" : "비활성", item.usageCount()});
        fill(list, rows);
        message.setText("전체 " + items.size() + "개 근무표");
        buttons();
    }

    private WorkScheduleDTO selected() {
        int view = list.getSelectedRow();
        return view < 0 ? null : items.get(list.convertRowIndexToModel(view));
    }

    private void buttons() {
        WorkScheduleDTO item = selected();
        edit.setEnabled(item != null);
        toggle.setEnabled(item != null);
        delete.setEnabled(item != null);
        toggle.setText(item == null ? "활성 상태 변경" : item.active() ? "비활성화" : "활성화");
    }

    private void form(WorkScheduleDTO current) throws Exception {
        boolean inserting = current == null;
        JTextField name = new JTextField(inserting ? "" : current.name(), 18);
        JTextField start = new JTextField(inserting ? "09:00" : current.start().toString(), 8);
        JTextField end = new JTextField(inserting ? "18:00" : current.end().toString(), 8);
        JTextField breaks = new JTextField(inserting ? "60" : String.valueOf(current.breakMinutes()), 8);
        JTextField from = new JTextField(inserting ? LocalDate.now().toString() : current.effectiveFrom().toString(), 10);
        JTextField to = new JTextField(inserting || current.effectiveTo() == null ? "" : current.effectiveTo().toString(), 10);
        JPanel form = new JPanel(new GridLayout(0, 2, 8, 8));
        addField(form, "근무유형명", name); addField(form, "시작 시간 (HH:mm)", start);
        addField(form, "종료 시간 (HH:mm)", end); addField(form, "휴게시간 (분)", breaks);
        addField(form, "적용 시작일 (yyyy-MM-dd)", from); addField(form, "적용 종료일 (선택)", to);
        while (JOptionPane.showConfirmDialog(typeDialog, form, inserting ? "근무유형 등록" : "근무유형 수정",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            try {
                String scheduleName = name.getText().strip();
                if (scheduleName.isEmpty() || scheduleName.length() > 50)
                    throw new IllegalArgumentException("근무유형명은 1~50자로 입력하세요.");
                LocalTime startTime = LocalTime.parse(start.getText().strip());
                LocalTime endTime = LocalTime.parse(end.getText().strip());
                int breakMinutes;
                try { breakMinutes = Integer.parseInt(breaks.getText().strip()); }
                catch (NumberFormatException e) { throw new IllegalArgumentException("휴게시간은 정수로 입력하세요."); }
                if (breakMinutes < 0) throw new IllegalArgumentException("휴게시간은 0 이상이어야 합니다.");
                LocalDate effectiveFrom = LocalDate.parse(from.getText().strip());
                LocalDate effectiveTo = to.getText().isBlank() ? null : LocalDate.parse(to.getText().strip());
                if (effectiveTo != null && effectiveTo.isBefore(effectiveFrom))
                    throw new IllegalArgumentException("적용 종료일은 적용 시작일보다 빠를 수 없습니다.");
                dao.save(new WorkScheduleDTO(inserting ? 0 : current.id(), scheduleName,
                        startTime, endTime, breakMinutes, effectiveFrom, effectiveTo,
                        inserting || current.active(), 0));
                search();
                message.setText(inserting ? "근무표를 등록했습니다." : "근무표를 수정했습니다.");
                return;
            } catch (DateTimeParseException e) {
                JOptionPane.showMessageDialog(typeDialog, "시간은 HH:mm, 날짜는 yyyy-MM-dd 형식으로 입력하세요.");
            } catch (IllegalArgumentException e) {
                JOptionPane.showMessageDialog(typeDialog, e.getMessage());
            }
        }
    }

    private void changeActive() throws Exception {
        WorkScheduleDTO item = selected();
        if (item == null) return;
        boolean active = !item.active();
        if (JOptionPane.showConfirmDialog(typeDialog, "'" + item.name() + "' 근무표를 " +
                (active ? "활성화" : "비활성화") + "할까요?", "상태 변경",
                JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        dao.setActive(item.id(), active);
        search();
        message.setText("근무표 상태를 변경했습니다.");
    }

    private void deleteType() throws Exception {
        WorkScheduleDTO item = selected();
        if (item == null) return;
        if (item.usageCount() > 0)
            throw new IllegalArgumentException("참조 근태 기록이 있는 근무유형은 삭제할 수 없습니다. 비활성화하세요.");
        if (JOptionPane.showConfirmDialog(typeDialog, "'" + item.name() + "' 근무유형을 삭제할까요?",
                "근무유형 삭제", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        dao.deleteType(item.id());
        search();
        JOptionPane.showMessageDialog(typeDialog, "근무유형을 삭제했습니다.");
    }

    private void addField(JPanel form, String label, JComponent field) {
        form.add(new JLabel(label)); form.add(field);
    }
}
