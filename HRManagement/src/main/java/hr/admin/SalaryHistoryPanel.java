package hr.admin;

import hr.common.ScreenPanel;
import hr.dao.SalaryHistoryDAO;
import hr.dto.ReferenceOptionDTO;
import hr.dto.SalaryHistoryDTO;
import javax.swing.*;
import java.awt.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;

/** 직원별 기본급 이력을 조회하고 신규 이력을 등록한다. */
public class SalaryHistoryPanel extends ScreenPanel {
    private final SalaryHistoryDAO dao = new SalaryHistoryDAO();
    private final JTextField keyword = new JTextField(16);
    private final JTable list = table("이력ID", "사번", "이름", "기본급/시급", "적용 시작", "적용 종료", "변경 사유",
            "현재 직급", "현재 고용형태", "현재 급여 유형", "직원 확정·지급 급여 건수");

    public SalaryHistoryPanel() {
        super("기본급 이력 관리");
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(new JLabel("사번·이름")); top.add(keyword);
        JButton search = new JButton("검색"); top.add(search);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton refresh = new JButton("새로고침");
        JButton add = new JButton("기본급 이력 등록");
        buttons.add(refresh); buttons.add(add);
        list.setAutoCreateRowSorter(true);
        list.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        int[] widths = {70, 100, 100, 120, 110, 110, 180, 120, 130, 130, 180};
        for (int i = 0; i < widths.length; i++) list.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        body.add(top, BorderLayout.NORTH);
        body.add(new JScrollPane(list), BorderLayout.CENTER);
        body.add(buttons, BorderLayout.SOUTH);
        search.addActionListener(e -> act(this::search));
        keyword.addActionListener(e -> act(this::search));
        refresh.addActionListener(e -> act(this::refresh));
        add.addActionListener(e -> act(this::form));
    }

    @Override
    public void refresh() throws Exception { search(); }

    private void search() throws Exception {
        List<SalaryHistoryDTO> items = dao.findAll(keyword.getText());
        java.util.ArrayList<Object[]> rows = new java.util.ArrayList<>();
        for (SalaryHistoryDTO item : items) rows.add(new Object[]{item.id(), item.employeeNo(),
                item.employeeName(), item.baseSalary().toPlainString(), item.effectiveFrom(),
                item.effectiveTo(), item.reason(), item.positionName(), item.employmentTypeName(),
                item.payType(), item.confirmedPayrollCount()});
        fill(list, rows);
        message.setText("전체 " + items.size() + "건의 기본급 이력");
    }

    private void form() throws Exception {
        JComboBox<ReferenceOptionDTO> employee = new JComboBox<>();
        for (ReferenceOptionDTO item : dao.findEmployees()) employee.addItem(item);
        JTextField salary = new JTextField(16);
        JTextField from = new JTextField(LocalDate.now().toString(), 12);
        JTextField to = new JTextField(12);
        JTextField reason = new JTextField(20);
        JPanel fields = new JPanel(new GridLayout(0, 2, 8, 8));
        fields.add(new JLabel("직원")); fields.add(employee);
        fields.add(new JLabel("기본급/시급 (소수 둘째 자리까지)")); fields.add(salary);
        fields.add(new JLabel("적용 시작일 (yyyy-MM-dd)")); fields.add(from);
        fields.add(new JLabel("적용 종료일 (선택)")); fields.add(to);
        fields.add(new JLabel("변경 사유 (선택)")); fields.add(reason);
        while (JOptionPane.showConfirmDialog(this, fields, "기본급 이력 등록",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            try {
                ReferenceOptionDTO emp = (ReferenceOptionDTO) employee.getSelectedItem();
                if (emp == null) throw new IllegalArgumentException("직원을 선택하세요.");
                BigDecimal amount;
                try { amount = new BigDecimal(salary.getText().strip().replace(",", "")); }
                catch (NumberFormatException e) { throw new IllegalArgumentException("기본급은 숫자로 입력하세요."); }
                if (amount.scale() > 2 || amount.precision() - amount.scale() > 10)
                    throw new IllegalArgumentException("기본급은 소수 둘째 자리, 정수 10자리 이내로 입력하세요.");
                LocalDate effectiveFrom = LocalDate.parse(from.getText().strip());
                LocalDate effectiveTo = to.getText().isBlank() ? null : LocalDate.parse(to.getText().strip());
                if (effectiveTo != null && effectiveTo.isBefore(effectiveFrom))
                    throw new IllegalArgumentException("적용 종료일은 적용 시작일보다 빠를 수 없습니다.");
                String changeReason = reason.getText().strip();
                if (changeReason.length() > 255)
                    throw new IllegalArgumentException("변경 사유는 255자 이내로 입력하세요.");
                dao.insert(new SalaryHistoryDTO(0, emp.id(), null, null, amount,
                        effectiveFrom, effectiveTo, changeReason.isEmpty() ? null : changeReason, null, null, null, 0));
                search();
                message.setText("기본급 이력을 등록했습니다.");
                return;
            } catch (DateTimeParseException e) {
                JOptionPane.showMessageDialog(this, "날짜는 yyyy-MM-dd 형식으로 입력하세요.");
            } catch (IllegalArgumentException e) {
                JOptionPane.showMessageDialog(this, e.getMessage());
            }
        }
    }
}
