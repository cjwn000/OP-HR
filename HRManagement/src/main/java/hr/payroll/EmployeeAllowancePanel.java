package hr.payroll;

import hr.common.ComboItem;
import hr.common.ScreenPanel;
import hr.dao.ScreenDAO;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * ADM-14 직원별 수당 적용.
 * 어떤 직원에게 어떤 수당을 언제부터 언제까지, 얼마(개별금액)로 적용할지 설정한다.
 * 개별금액이 비어 있으면 수당 항목의 기본값(기본금액/계수)을 쓴다.
 * 공제(DEDUCT_*)는 전 직원 자동 적용이므로, 직원별로 금액을 다르게 할 때만 등록한다.
 */
public class EmployeeAllowancePanel extends ScreenPanel {

    // 조회 결과의 숨은 열 위치
    private static final int ID = 0, TYPE_ID = 8, OVERRIDE = 9;

    private final JTextField search = new JTextField(10);
    private final DefaultListModel<ComboItem> employeeModel = new DefaultListModel<>();
    private final JList<ComboItem> employees = new JList<>(employeeModel);
    private List<ComboItem> allEmployees = List.of();

    private final JTable list = table("ID", "항목명", "계산방식", "기본값", "개별금액", "적용 시작", "적용 종료", "활성");
    private final JComboBox<ComboItem> type = new JComboBox<>();
    private final JTextField amount = new JTextField(9);
    private final JTextField from = new JTextField(9);
    private final JTextField to = new JTextField(9);

    private List<Object[]> rows = List.of();
    private Object[] selected;

    public EmployeeAllowancePanel() {
        super("직원별 수당 적용");

        JPanel left = new JPanel(new BorderLayout(4, 4));
        left.setBorder(BorderFactory.createTitledBorder("직원"));
        JPanel searchRow = new JPanel(new FlowLayout(FlowLayout.LEFT));
        searchRow.add(new JLabel("검색"));
        searchRow.add(search);
        left.add(searchRow, BorderLayout.NORTH);
        employees.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        left.add(new JScrollPane(employees));

        JPanel form = new JPanel(new FlowLayout(FlowLayout.LEFT));
        form.setBorder(BorderFactory.createTitledBorder("수당 적용"));
        form.add(new JLabel("항목"));
        form.add(type);
        form.add(new JLabel("개별금액"));
        form.add(amount);
        form.add(new JLabel("시작"));
        form.add(from);
        form.add(new JLabel("종료"));
        form.add(to);
        JButton add = new JButton("추가"), edit = new JButton("수정"), end = new JButton("적용 종료");
        form.add(add);
        form.add(edit);
        form.add(end);

        JPanel right = new JPanel(new BorderLayout(4, 4));
        right.add(new JScrollPane(list));
        JPanel south = new JPanel(new BorderLayout());
        south.add(form, BorderLayout.NORTH);
        south.add(new JLabel("개별금액을 비우면 항목 기본값 사용 · 날짜 형식 yyyy-MM-dd · 공제 항목은 전 직원 자동 적용(개별 금액이 필요할 때만 등록)"),
                BorderLayout.SOUTH);
        right.add(south, BorderLayout.SOUTH);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, left, right);
        split.setDividerLocation(220);
        body.add(split);

        search.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { filterEmployees(); }
            public void removeUpdate(DocumentEvent e) { filterEmployees(); }
            public void changedUpdate(DocumentEvent e) { filterEmployees(); }
        });
        employees.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) act(this::loadAllowances);
        });
        list.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && list.getSelectedRow() >= 0) select(rows.get(list.getSelectedRow()));
        });
        add.addActionListener(e -> act(this::addAllowance));
        edit.addActionListener(e -> act(this::editAllowance));
        end.addActionListener(e -> act(this::endAllowance));
    }

    @Override
    public void refresh() throws Exception {
        int current = employees.getSelectedValue() == null ? 0 : employees.getSelectedValue().id();

        allEmployees = new ArrayList<>();
        for (Object[] r : ScreenDAO.query(
                "SELECT employee_id, CONCAT(employee_no,' ',name) FROM employees "
                        + "WHERE status<>'RESIGNED' ORDER BY employee_no"))
            allEmployees.add(new ComboItem(((Number) r[0]).intValue(), (String) r[1]));
        filterEmployees();

        for (int i = 0; i < employeeModel.size(); i++)
            if (employeeModel.get(i).id() == current) employees.setSelectedIndex(i);

        ComboItem.fill(type, null, ScreenDAO.query(
                "SELECT allowance_type_id, CONCAT(allowance_name,' (',calculation_type,')') FROM allowance_types "
                        + "WHERE is_active=TRUE ORDER BY allowance_type_id"));

        loadAllowances();
    }

    private void filterEmployees() {
        String q = search.getText().trim();
        employeeModel.clear();
        for (ComboItem c : allEmployees)
            if (c.name().contains(q)) employeeModel.addElement(c);
    }

    private void loadAllowances() throws Exception {
        clearForm();
        ComboItem emp = employees.getSelectedValue();
        if (emp == null) {
            rows = List.of();
            fill(list, rows);
            return;
        }

        rows = ScreenDAO.query(
                "SELECT ea.employee_allowance_id, at.allowance_name, at.calculation_type, "
                        + "COALESCE(FORMAT(at.default_amount,0), CONCAT('×', at.multiplier+0)), "
                        + "FORMAT(ea.amount_override,0), ea.effective_from, ea.effective_to, IF(ea.is_active,'Y','N'), "
                        + "ea.allowance_type_id, ea.amount_override "
                        + "FROM employee_allowances ea JOIN allowance_types at ON ea.allowance_type_id=at.allowance_type_id "
                        + "WHERE ea.employee_id=? ORDER BY ea.is_active DESC, ea.effective_from DESC",
                emp.id());
        fill(list, rows);
        if (rows.isEmpty()) message.setText(emp.name() + " 직원에게 적용된 수당이 없습니다.");
    }

    private void select(Object[] row) {
        selected = row;
        ComboItem.select(type, ((Number) row[TYPE_ID]).intValue());
        amount.setText(row[OVERRIDE] == null ? "" : new BigDecimal(row[OVERRIDE].toString()).toPlainString());
        from.setText(String.valueOf(row[5]));
        to.setText(row[6] == null ? "" : String.valueOf(row[6]));
    }

    private void clearForm() {
        selected = null;
        amount.setText("");
        from.setText(LocalDate.now().withDayOfMonth(1).toString());
        to.setText("");
    }

    private record Form(int employeeId, int typeId, BigDecimal amount, LocalDate from, LocalDate to) {
    }

    private Form form() {
        ComboItem emp = employees.getSelectedValue();
        if (emp == null) throw new IllegalArgumentException("직원을 선택하세요.");
        if (!(type.getSelectedItem() instanceof ComboItem t)) throw new IllegalArgumentException("수당 항목을 선택하세요.");

        BigDecimal amt = null;
        String a = amount.getText().trim().replace(",", "");
        if (!a.isEmpty()) {
            try {
                amt = new BigDecimal(a);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("개별금액은 숫자로 입력하세요.");
            }
            if (amt.signum() < 0) throw new IllegalArgumentException("개별금액은 0 이상이어야 합니다.");
        }

        LocalDate f = date(from, "시작일"), t2 = date(to, "종료일");
        if (f == null) throw new IllegalArgumentException("시작일을 입력하세요.");
        if (t2 != null && t2.isBefore(f)) throw new IllegalArgumentException("종료일은 시작일 이후여야 합니다.");

        return new Form(emp.id(), t.id(), amt, f, t2);
    }

    /** 같은 직원·같은 항목의 활성 적용 기간이 겹치면 막는다 (수정 시 자기 자신 제외) */
    private void checkOverlap(Form f, int selfId) throws Exception {
        long n = ((Number) ScreenDAO.query(
                "SELECT COUNT(*) FROM employee_allowances WHERE employee_id=? AND allowance_type_id=? "
                        + "AND is_active=TRUE AND employee_allowance_id<>? "
                        + "AND effective_from<=COALESCE(?,'9999-12-31') AND (effective_to IS NULL OR effective_to>=?)",
                f.employeeId(), f.typeId(), selfId, f.to(), f.from()).get(0)[0]).longValue();
        if (n > 0) throw new IllegalArgumentException("같은 항목의 적용 기간이 겹칩니다. 기존 적용을 종료하거나 기간을 조정하세요.");
    }

    private void addAllowance() throws Exception {
        Form f = form();
        checkOverlap(f, 0);
        ScreenDAO.update(
                "INSERT INTO employee_allowances(employee_id,allowance_type_id,amount_override,effective_from,effective_to,is_active) "
                        + "VALUES(?,?,?,?,?,TRUE)",
                f.employeeId(), f.typeId(), f.amount(), f.from(), f.to());
        loadAllowances();
        message.setText("수당을 추가했습니다.");
    }

    private void editAllowance() throws Exception {
        if (selected == null) throw new IllegalArgumentException("수정할 적용 내역을 선택하세요.");
        Form f = form();
        if (f.typeId() != ((Number) selected[TYPE_ID]).intValue())
            throw new IllegalArgumentException("항목은 바꿀 수 없습니다. 적용 종료 후 새로 추가하세요.");

        int id = ((Number) selected[ID]).intValue();
        if ("Y".equals(selected[7])) checkOverlap(f, id);
        ScreenDAO.update(
                "UPDATE employee_allowances SET amount_override=?, effective_from=?, effective_to=? "
                        + "WHERE employee_allowance_id=?",
                f.amount(), f.from(), f.to(), id);
        loadAllowances();
        message.setText("수정했습니다.");
    }

    private void endAllowance() throws Exception {
        if (selected == null) throw new IllegalArgumentException("종료할 적용 내역을 선택하세요.");
        if (!"Y".equals(selected[7])) throw new IllegalArgumentException("이미 종료된 적용입니다.");

        String input = JOptionPane.showInputDialog(this, "적용 종료일 (yyyy-MM-dd)", LocalDate.now().toString());
        if (input == null) return;

        LocalDate end;
        try {
            end = LocalDate.parse(input.trim());
        } catch (java.time.DateTimeException e) {
            throw new IllegalArgumentException("종료일은 yyyy-MM-dd 형식으로 입력하세요.");
        }
        if (end.isBefore(LocalDate.parse(String.valueOf(selected[5]))))
            throw new IllegalArgumentException("종료일은 시작일 이후여야 합니다.");

        ScreenDAO.update(
                "UPDATE employee_allowances SET effective_to=?, is_active=FALSE WHERE employee_allowance_id=?",
                end, selected[ID]);
        loadAllowances();
        message.setText("적용을 종료했습니다.");
    }
}
