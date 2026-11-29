package hr.common;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.List;

public abstract class ScreenPanel extends JPanel {

    protected final JLabel message = new JLabel(" ");
    protected final JPanel body = new JPanel(new BorderLayout(12, 12));

    public ScreenPanel(String title) {
        super(new BorderLayout(12, 12));

        setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));

        JLabel h = new JLabel(title);
        h.setFont(h.getFont().deriveFont(Font.BOLD, 24f));

        add(h, BorderLayout.NORTH);
        add(body);
        add(message, BorderLayout.SOUTH);
    }

    public abstract void refresh() throws Exception;

    public final void reload() {
        try {
            message.setText(" ");
            refresh();

        } catch (Exception e) {
            message.setText("정보를 불러오지 못했습니다. DB 설정을 확인하세요.");
            e.printStackTrace();
        }
    }

    protected JTable table(String... columns) {
        return new JTable(new DefaultTableModel(columns, 0) {
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        });
    }

    protected void fill(JTable t, List<Object[]> rows) {
        DefaultTableModel m = (DefaultTableModel) t.getModel();

        m.setRowCount(0);

        for (Object[] r : rows)
            m.addRow(r);
    }

    protected String text(Object o) {
        return o == null ? "미등록" : o.toString();
    }

    protected String money(Object o) {
        return o == null ? "-" : String.format(
                "%,.0f 원", new java.math.BigDecimal(o.toString())
        );
    }
}