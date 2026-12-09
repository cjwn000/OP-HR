package hr.performance;

import user1.performance.Evaluation;
import user1.performance.MyEvaluationDAO;
import user1.performance.performanceAD.PerformanceAdminPanel;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.util.ArrayList;
import java.util.List;

/**
 * USR-08 평가 결과 (UserMainFrame 의 CardLayout 카드).
 *
 * 레이아웃: BorderLayout
 *   NORTH  : GridLayout(1x3) 요약 카드 [최근 평가 등급 | 최근 점수 JProgressBar | 전체 평균]
 *   CENTER : 본인 평가 이력 JTable (등급 색상)
 *   SOUTH  : 선택한 평가의 코멘트 JTextArea (읽기 전용)
 *
 * 조회: performance JOIN employees WHERE employee_id = Session.employeeId (수정·삭제 없음)
 */
public class MyEvaluationPanel extends JPanel {

    private final MyEvaluationDAO dao = new MyEvaluationDAO();

    private final JLabel periodLabel = new JLabel("-", SwingConstants.CENTER);
    private final JLabel gradeLabel = new JLabel("-", SwingConstants.CENTER);
    private final JProgressBar scoreBar = new JProgressBar(0, 100);
    private final JLabel avgLabel = new JLabel("-", SwingConstants.CENTER);
    private final JLabel countLabel = new JLabel(" ", SwingConstants.CENTER);

    private final DefaultTableModel model = new DefaultTableModel(
            new String[]{"평가기간", "점수", "등급", "평가자", "평가일"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable table = new JTable(model);
    private final List<Evaluation> rows = new ArrayList<>();
    private final JTextArea commentArea = new JTextArea(5, 40);
    private final JLabel commentTitle = new JLabel("평가 코멘트");

    public MyEvaluationPanel() {
        setLayout(new BorderLayout(10, 10));
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        JPanel north = new JPanel(new BorderLayout(0, 8));
        JLabel title = new JLabel("평가 결과");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 16f));
        north.add(title, BorderLayout.NORTH);
        north.add(buildSummary(), BorderLayout.CENTER);
        add(north, BorderLayout.NORTH);

        table.setRowHeight(24);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getTableHeader().setReorderingAllowed(false);
        table.setFillsViewportHeight(true);
        table.getColumnModel().getColumn(2).setCellRenderer(new PerformanceAdminPanel.GradeRenderer());
        add(new JScrollPane(table), BorderLayout.CENTER);

        commentArea.setEditable(false);
        commentArea.setLineWrap(true);
        commentArea.setWrapStyleWord(true);
        JPanel south = new JPanel(new BorderLayout(0, 4));
        commentTitle.setFont(commentTitle.getFont().deriveFont(Font.BOLD));
        south.add(commentTitle, BorderLayout.NORTH);
        south.add(new JScrollPane(commentArea), BorderLayout.CENTER);
        add(south, BorderLayout.SOUTH);

        // 행 선택 → 코멘트 표시
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) showComment();
        });
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                loadData();
            }
        });
        loadData();
    }

    private JPanel buildSummary() {
        JPanel p = new JPanel(new GridLayout(1, 3, 10, 0));

        JPanel gradeCard = card("최근 평가 등급");
        gradeLabel.setFont(gradeLabel.getFont().deriveFont(Font.BOLD, 34f));
        gradeCard.add(gradeLabel, BorderLayout.CENTER);
        periodLabel.setForeground(Color.GRAY);
        gradeCard.add(periodLabel, BorderLayout.SOUTH);
        p.add(gradeCard);

        JPanel scoreCard = card("최근 점수");
        scoreBar.setStringPainted(true);
        scoreBar.setPreferredSize(new Dimension(0, 28));
        scoreBar.setFont(scoreBar.getFont().deriveFont(Font.BOLD, 14f));
        JPanel barWrap = new JPanel(new BorderLayout());
        barWrap.setBorder(BorderFactory.createEmptyBorder(14, 6, 14, 6));
        barWrap.add(scoreBar, BorderLayout.CENTER);
        scoreCard.add(barWrap, BorderLayout.CENTER);
        p.add(scoreCard);

        JPanel avgCard = card("전체 평균");
        avgLabel.setFont(avgLabel.getFont().deriveFont(Font.BOLD, 26f));
        avgCard.add(avgLabel, BorderLayout.CENTER);
        countLabel.setForeground(Color.GRAY);
        avgCard.add(countLabel, BorderLayout.SOUTH);
        p.add(avgCard);
        return p;
    }

    private static JPanel card(String name) {
        JPanel c = new JPanel(new BorderLayout(0, 4));
        c.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0xDDDDDD)),
                BorderFactory.createEmptyBorder(10, 10, 10, 10)));
        c.setPreferredSize(new Dimension(0, 110));
        JLabel l = new JLabel(name, SwingConstants.CENTER);
        l.setForeground(Color.DARK_GRAY);
        c.add(l, BorderLayout.NORTH);
        return c;
    }

    public void loadData() {
        try {
            List<Evaluation> list = dao.findMine();
            model.setRowCount(0);
            rows.clear();
            int sum = 0;
            for (Evaluation v : list) {
                rows.add(v);
                sum += v.score;
                model.addRow(new Object[]{
                        v.period, v.score, v.grade(),
                        v.evaluatorName == null ? "-" : v.evaluatorName,
                        v.createdAt == null ? "-" : v.createdAt.toLocalDate().toString()
                });
            }

            if (list.isEmpty()) {
                gradeLabel.setText("-");
                gradeLabel.setForeground(Color.GRAY);
                periodLabel.setText("아직 평가 결과가 없습니다.");
                scoreBar.setValue(0);
                scoreBar.setString("-");
                avgLabel.setText("-");
                countLabel.setText(" ");
                commentArea.setText("");
                return;
            }
            Evaluation latest = list.get(0);   // 최근 기간 순 정렬
            gradeLabel.setText(latest.grade());
            gradeLabel.setForeground(PerformanceAdminPanel.gradeColor(latest.grade()));
            periodLabel.setText(latest.period);
            scoreBar.setValue(latest.score);
            scoreBar.setString(latest.score + " / 100");
            avgLabel.setText(String.format("%.1f점", (double) sum / list.size()));
            countLabel.setText("평가 " + list.size() + "회");
            table.setRowSelectionInterval(0, 0);
        } catch (Exception ex) {
            String msg = ex instanceof java.sql.SQLException ? "DB 오류: " + ex.getMessage() : ex.getMessage();
            JOptionPane.showMessageDialog(this, msg, "평가 결과", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void showComment() {
        int row = table.getSelectedRow();
        if (row < 0) {
            commentArea.setText("");
            commentTitle.setText("평가 코멘트");
            return;
        }
        Evaluation v = rows.get(table.convertRowIndexToModel(row));
        commentTitle.setText("평가 코멘트 · " + v.period);
        commentArea.setText(v.comment == null || v.comment.isBlank() ? "(코멘트 없음)" : v.comment);
        commentArea.setCaretPosition(0);
    }
}
