package hr.payroll;

import hr.dao.ScreenDAO;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.awt.print.PrinterException;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.sql.SQLException;
import java.util.List;

/**
 * ADM-16 급여 명세 상세(관리자). 조회 전용 모달.
 * 항목명은 확정 당시 스냅샷을 보여 주고, 현재 항목명과 다르면 툴팁으로 알려 준다.
 */
public class PayslipDialog extends JDialog {

    public PayslipDialog(Window owner, int payrollId) throws SQLException {
        super(owner, ModalityType.APPLICATION_MODAL);

        Object[] h = ScreenDAO.query(
                "SELECT p.pay_year_month, e.employee_no, e.name, d.dept_name, pos.position_name, p.status, "
                        + "DATE_FORMAT(p.confirmed_at,'%Y-%m-%d %H:%i'), p.base_amount, p.allowance_total, "
                        + "p.deduction_total, p.net_amount "
                        + "FROM payroll p JOIN employees e ON p.employee_id=e.employee_id "
                        + "JOIN departments d ON e.dept_id=d.dept_id "
                        + "JOIN positions pos ON e.position_id=pos.position_id WHERE p.payroll_id=?",
                payrollId).get(0);

        List<Object[]> details = ScreenDAO.query(
                "SELECT d.item_type, d.item_name_snapshot, FORMAT(d.amount,0), at.allowance_name, d.amount "
                        + "FROM payroll_details d LEFT JOIN allowance_types at ON d.allowance_type_id=at.allowance_type_id "
                        + "WHERE d.payroll_id=? ORDER BY FIELD(d.item_type,'BASE','ALLOWANCE','DEDUCTION'), d.detail_id",
                payrollId);

        String title = "급여 명세 상세 - " + h[0] + " / " + h[1] + " " + h[2];
        setTitle(title);

        JLabel header = new JLabel(String.format("부서 %s · 직급 %s · 상태 %s · 확정일시 %s",
                h[3], h[4], h[5], h[6] == null ? "-" : h[6]));

        DefaultTableModel model = new DefaultTableModel(new String[]{"구분", "항목명(스냅샷)", "금액"}, 0) {
            @Override
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };
        for (Object[] d : details) model.addRow(new Object[]{d[0], d[1], d[2]});

        JTable table = new JTable(model) {
            @Override
            public String getToolTipText(MouseEvent e) {
                int row = rowAtPoint(e.getPoint());
                if (row < 0) return null;
                Object current = details.get(row)[3];
                return current != null && !current.equals(details.get(row)[1]) ? "현재 이름: " + current : null;
            }
        };

        String formula = String.format("기본급 %,.0f + 수당 %,.0f − 공제 %,.0f = %,.0f원",
                dec(h[7]), dec(h[8]), dec(h[9]), dec(h[10]));
        JLabel total = new JLabel(formula);
        total.setFont(total.getFont().deriveFont(Font.BOLD, 15f));

        // 합계 검증: BASE + ALLOWANCE − DEDUCTION = net_amount
        BigDecimal check = BigDecimal.ZERO;
        for (Object[] d : details) {
            BigDecimal amt = dec(d[4]);
            check = "DEDUCTION".equals(d[0]) ? check.subtract(amt) : check.add(amt);
        }
        JLabel warning = new JLabel(check.compareTo(dec(h[10])) == 0 ? " "
                : "상세 합계(" + String.format("%,.0f", check) + ")가 실지급액과 다릅니다. 재계산이 필요합니다.");
        warning.setForeground(Color.RED);

        JButton print = new JButton("인쇄"), saveText = new JButton("텍스트 저장"), close = new JButton("닫기");
        print.addActionListener(e -> {
            try {
                table.print();
            } catch (PrinterException ex) {
                JOptionPane.showMessageDialog(this, "인쇄 실패: " + ex.getMessage());
            }
        });
        saveText.addActionListener(e -> {
            StringBuilder sb = new StringBuilder(title).append('\n').append(header.getText()).append("\n\n");
            for (Object[] d : details) sb.append(String.format("%-10s %-20s %15s%n", d[0], d[1], d[2]));
            sb.append('\n').append(formula).append('\n');
            saveAsText(sb.toString(), h[0] + "_" + h[1] + "_급여명세.txt");
        });
        close.addActionListener(e -> dispose());

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(print);
        buttons.add(saveText);
        buttons.add(close);

        JPanel south = new JPanel(new GridLayout(0, 1));
        south.add(total);
        south.add(warning);
        south.add(buttons);

        JPanel root = new JPanel(new BorderLayout(8, 8));
        root.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        root.add(header, BorderLayout.NORTH);
        root.add(new JScrollPane(table));
        root.add(south, BorderLayout.SOUTH);
        setContentPane(root);

        setSize(560, 460);
        setLocationRelativeTo(owner);
    }

    private void saveAsText(String text, String fileName) {
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new java.io.File(fileName));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        try {
            Files.writeString(chooser.getSelectedFile().toPath(), text, StandardCharsets.UTF_8);
            JOptionPane.showMessageDialog(this, "저장했습니다.");
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "저장 실패: " + ex.getMessage());
        }
    }

    private static BigDecimal dec(Object o) {
        return new BigDecimal(o.toString());
    }
}
