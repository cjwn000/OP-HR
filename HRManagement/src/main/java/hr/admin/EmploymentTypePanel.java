package hr.admin;

import hr.common.ScreenPanel;
import hr.dao.EmploymentTypeDAO;
import hr.dto.EmploymentTypeDTO;
import javax.swing.*;
import java.awt.*;
import java.sql.SQLIntegrityConstraintViolationException;
import java.util.List;

/** 고용형태 정보를 조회하고 등록·수정·비활성화하는 화면. */
public class EmploymentTypePanel extends ScreenPanel {
    private final EmploymentTypeDAO dao = new EmploymentTypeDAO();
    private final JTextField keyword = new JTextField(16);
    private final JTable list = table("ID", "고용형태명", "급여 유형", "기본 계약개월", "설명", "상태", "참조 직원 수");
    private final JButton edit = new JButton("수정");
    private final JButton toggle = new JButton("활성 상태 변경");
    private List<EmploymentTypeDTO> items = List.of();

    public EmploymentTypePanel() {
        super("고용형태 관리");
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(new JLabel("고용형태명")); top.add(keyword);
        JButton search = new JButton("검색"); top.add(search);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton refresh = new JButton("새로고침");
        JButton add = new JButton("신규 등록");
        JButton employees = new JButton("참조 직원 확인");
        buttons.add(employees);
        employees.addActionListener(e -> act(this::showEmployees));
        buttons.add(refresh); buttons.add(add); buttons.add(edit); buttons.add(toggle);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setAutoCreateRowSorter(true);
        body.add(top, BorderLayout.NORTH);
        body.add(new JScrollPane(list), BorderLayout.CENTER);
        body.add(buttons, BorderLayout.SOUTH);
        search.addActionListener(e -> act(this::search));
        keyword.addActionListener(e -> act(this::search));
        refresh.addActionListener(e -> act(this::refresh));
        add.addActionListener(e -> act(() -> form(null)));
        edit.addActionListener(e -> act(() -> { if (selected() != null) form(selected()); }));
        toggle.addActionListener(e -> act(this::changeActive));
        list.getSelectionModel().addListSelectionListener(e -> buttons());
        buttons();
    }

    @Override
    public void refresh() throws Exception { search(); }

    private void search() throws Exception {
        items = dao.findAll(keyword.getText());
        java.util.ArrayList<Object[]> rows = new java.util.ArrayList<>();
        for (EmploymentTypeDTO item : items) rows.add(new Object[]{item.id(), item.name(),
                item.payType(), item.contractMonths(), item.description(), item.active() ? "활성" : "비활성", item.usageCount()});
        fill(list, rows);
        message.setText("전체 " + items.size() + "개 고용형태");
        buttons();
    }

    private EmploymentTypeDTO selected() {
        int view = list.getSelectedRow();
        return view < 0 ? null : items.get(list.convertRowIndexToModel(view));
    }

    private void buttons() {
    EmploymentTypeDTO item = selected();

    // 고용형태를 선택한 경우 수정 버튼 활성화
    edit.setEnabled(item != null);

    // 참조 직원이 있는 활성 고용형태는 비활성화 불가
    toggle.setEnabled(item != null &&
            (!item.active() || item.usageCount() == 0));

    // 현재 활성 상태에 따라 버튼 이름 변경
    toggle.setText(item == null ? "활성 상태 변경"
            : item.active() ? "비활성화" : "활성화");

    // 비활성화할 수 없는 이유를 툴팁으로 표시
    if (item != null && item.active() && item.usageCount() > 0) {
        toggle.setToolTipText(
                "참조 직원이 있어 비활성화할 수 없습니다.");
    } else {
        toggle.setToolTipText(null);
    }
}

    private void showEmployees() throws Exception {
        EmploymentTypeDTO item = selected();
        if (item == null) throw new IllegalArgumentException("고용형태를 선택하세요.");
        JTable table = table("사번", "이름", "재직 상태");
        java.util.ArrayList<Object[]> rows = new java.util.ArrayList<>();
        for (var employee : dao.findEmployees(item.id())) rows.add(new Object[]{employee.employeeNo(), employee.name(), employee.status()});
        fill(table, rows);
        JScrollPane scroll = new JScrollPane(table);
        scroll.setPreferredSize(new Dimension(480, 300));
        JOptionPane.showMessageDialog(this, scroll, item.name() + " 참조 직원 (" + rows.size() + "명)", JOptionPane.PLAIN_MESSAGE);
    }

    private void form(EmploymentTypeDTO current) throws Exception {
        boolean inserting = current == null;
        JTextField name = new JTextField(inserting ? "" : current.name(), 18);
        JComboBox<String> payType = new JComboBox<>(new String[]{"MONTHLY", "HOURLY"});
        if (!inserting) payType.setSelectedItem(current.payType());
        JTextField months = new JTextField(inserting || current.contractMonths() == null
                ? "" : current.contractMonths().toString(), 10);
        JTextArea description = new JTextArea(inserting || current.description() == null
                ? "" : current.description(), 3, 20);
        description.setLineWrap(true);
        JPanel fields = new JPanel(new GridLayout(0, 2, 8, 8));
        fields.add(new JLabel("고용형태명")); fields.add(name);
        fields.add(new JLabel("급여 유형")); fields.add(payType);
        fields.add(new JLabel("기본 계약개월 (선택)")); fields.add(months);
        fields.add(new JLabel("설명 (선택)")); fields.add(new JScrollPane(description));
        while (JOptionPane.showConfirmDialog(this, fields, inserting ? "고용형태 등록" : "고용형태 수정",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            try {
                String typeName = name.getText().strip();
                if (typeName.isEmpty() || typeName.length() > 50)
                    throw new IllegalArgumentException("고용형태명은 1~50자로 입력하세요.");
                Integer contractMonths = null;
                if (!months.getText().isBlank()) {
                    try { contractMonths = Integer.valueOf(months.getText().strip()); }
                    catch (NumberFormatException e) { throw new IllegalArgumentException("기본 계약개월은 정수로 입력하세요."); }
                    if (contractMonths < 0) throw new IllegalArgumentException("기본 계약개월은 0 이상이어야 합니다.");
                }
                dao.save(new EmploymentTypeDTO(inserting ? 0 : current.id(), typeName,
                        (String) payType.getSelectedItem(), contractMonths,
                        description.getText().isBlank() ? null : description.getText().strip(),
                        inserting || current.active(), 0));
                search();
                message.setText(inserting ? "고용형태를 등록했습니다." : "고용형태를 수정했습니다.");
                return;
            } catch (SQLIntegrityConstraintViolationException e) {
                JOptionPane.showMessageDialog(this, "이미 등록된 고용형태명입니다.");
            } catch (IllegalArgumentException e) {
                JOptionPane.showMessageDialog(this, e.getMessage());
            }
        }
    }

   /**
 * 선택한 고용형태의 활성 상태를 변경한다.
 * 참조 직원이 존재하면 비활성화할 수 없다.
 */
private void changeActive() throws Exception {
    EmploymentTypeDTO item = selected();

    // 선택된 고용형태가 없으면 종료
    if (item == null) {
        return;
    }

    // 변경할 활성 상태
    boolean active = !item.active();

    // 비활성화하려는 경우 참조 직원 확인
    if (!active && !dao.findEmployees(item.id()).isEmpty()) {
        JOptionPane.showMessageDialog(
                this,
                "해당 고용형태를 참조하는 직원이 있어 비활성화할 수 없습니다.",
                "비활성화 불가",
                JOptionPane.WARNING_MESSAGE
        );
        search();
        return;
    }

    String action = active ? "활성화" : "비활성화";

    // 활성 상태 변경 여부 확인
    if (JOptionPane.showConfirmDialog(
            this,
            "'" + item.name() + "' 항목을 " + action + "할까요?",
            "상태 변경",
            JOptionPane.YES_NO_OPTION
    ) != JOptionPane.YES_OPTION) {
        return;
    }

    // DB의 활성 상태 변경
    dao.setActive(item.id(), active);

    // 변경된 고용형태 목록 다시 조회
    search();
    message.setText("고용형태 상태를 변경했습니다.");
}
}
