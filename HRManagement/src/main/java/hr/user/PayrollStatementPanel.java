package hr.user;

import hr.common.*;
import hr.dao.ScreenDAO;
import javax.swing.*;
import java.awt.*;

public class PayrollStatementPanel extends ScreenPanel {

    private final JComboBox<String> months = new JComboBox<>();
    private final JLabel summary = new JLabel();
    private final JTable details = table("구분", "항목명", "금액");

    public PayrollStatementPanel() {
        super("급여 명세");

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));

        top.add(new JLabel("급여연월"));
        top.add(months);

        JButton b = new JButton("조회");
        top.add(b);

        b.addActionListener(e -> {
            try {
                load();

            } catch (Exception ex) {
                message.setText("급여 조회 실패");
                ex.printStackTrace();
            }
        });

        body.add(top, BorderLayout.NORTH);
        body.add(new JScrollPane(details));
        body.add(summary, BorderLayout.SOUTH);
    }

    public void refresh() throws Exception {
        months.removeAllItems();

        for (var r : ScreenDAO.query(
                "SELECT pay_year_month "
                        + "FROM payroll "
                        + "WHERE employee_id=? "
                        + "AND status IN ('CONFIRMED','PAID') "
                        + "ORDER BY pay_year_month DESC",
                Session.employeeId
        ))
            months.addItem(text(r[0]));

        load();
    }

    private void load() throws Exception {
        summary.setText("");
        fill(details, java.util.List.of());

        if (months.getSelectedItem() == null) {
            message.setText("급여 명세가 없습니다.");
            return;
        }

        var rows = ScreenDAO.query(
                "SELECT payroll_id,base_amount,allowance_total,"
                        + "deduction_total,net_amount,status,confirmed_at "
                        + "FROM payroll "
                        + "WHERE employee_id=? AND pay_year_month=? "
                        + "AND status IN ('CONFIRMED','PAID')",
                Session.employeeId, months.getSelectedItem()
        );

        if (rows.isEmpty())
            return;

        var r = rows.get(0);

        summary.setText(
                "기본급 " + money(r[1])
                        + " | 수당 " + money(r[2])
                        + " | 공제 " + money(r[3])
                        + " | 실지급액 " + money(r[4])
        );

        message.setText(
                text(r[5]) + " / 확정일시: " + text(r[6])
        );

        fill(details, ScreenDAO.query(
                "SELECT d.item_type,d.item_name_snapshot,d.amount "
                        + "FROM payroll_details d "
                        + "JOIN payroll p ON p.payroll_id=d.payroll_id "
                        + "WHERE p.employee_id=? AND p.payroll_id=? "
                        + "AND p.status IN ('CONFIRMED','PAID') "
                        + "ORDER BY d.detail_id",
                Session.employeeId, r[0]
        ));
    }
}