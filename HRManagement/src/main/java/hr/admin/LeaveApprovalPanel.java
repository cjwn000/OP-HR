package hr.admin;

import hr.admin.LeaveApprovalService.PendingLeave;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.event.HierarchyEvent;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

/** ADM-12에서 대기 중인 휴가 신청을 조회하고 승인·반려한다. */
public class LeaveApprovalPanel extends JPanel {

    private final LeaveApprovalService service = new LeaveApprovalService();
    private final int approverId;

    private final DefaultTableModel model = new DefaultTableModel(
            new String[]{"직원 이름", "휴가 유형", "시작일", "종료일", "신청 사유"}, 0
    ) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };

    private final JTable table = new JTable(model);
    private final JButton refreshButton = new JButton("새로고침");
    private final JButton approveButton = new JButton("승인");
    private final JButton rejectButton = new JButton("반려");
    private final JLabel statusLabel = new JLabel(" ");

    private List<PendingLeave> requests = List.of();
    private boolean busy;

    public LeaveApprovalPanel(int approverId) {
        this.approverId = approverId;

        setLayout(new BorderLayout(0, 8));
        table.setAutoCreateRowSorter(true);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFillsViewportHeight(true);
        add(new JScrollPane(table), BorderLayout.CENTER);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(refreshButton);
        buttons.add(approveButton);
        buttons.add(rejectButton);

        JPanel footer = new JPanel(new BorderLayout());
        footer.add(statusLabel, BorderLayout.CENTER);
        footer.add(buttons, BorderLayout.EAST);
        add(footer, BorderLayout.SOUTH);

        refreshButton.addActionListener(event -> reload());
        approveButton.addActionListener(event -> decide(true));
        rejectButton.addActionListener(event -> decide(false));
        table.getSelectionModel().addListSelectionListener(event -> updateButtons());

        // 관리자 메뉴에서 이 화면이 표시될 때 목록을 조회한다.
        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0
                    && isShowing()) {
                reload();
            }
        });

        updateButtons();
    }

    public void reload() {
        runTask("휴가 신청을 불러오는 중...", service::findPending, loaded -> {
            table.clearSelection();
            model.setRowCount(0);
            requests = loaded;

            for (PendingLeave request : requests) {
                model.addRow(new Object[]{
                        request.employeeName(), request.leaveName(),
                        request.startDate(), request.endDate(), request.reason()
                });
            }

            statusLabel.setText("승인 대기 " + requests.size() + "건");
        });
    }

    private void decide(boolean approve) {
        int row = table.getSelectedRow();
        if (busy || row < 0) {
            return;
        }

        // 표를 정렬해도 선택한 신청의 실제 ID를 사용한다.
        PendingLeave request = requests.get(table.convertRowIndexToModel(row));
        String action = approve ? "승인" : "반려";
        String message = request.employeeName() + "님의 " + request.leaveName()
                + " 신청을 " + action + "할까요?\n"
                + request.startDate() + " ~ " + request.endDate();

        if (JOptionPane.showConfirmDialog(
                this, message, "휴가 " + action, JOptionPane.YES_NO_OPTION
        ) != JOptionPane.YES_OPTION) {
            return;
        }

        runTask("휴가 신청을 처리하는 중...",
                () -> service.decide(request.id(), approverId, approve),
                changed -> {
                    if (!changed) {
                        JOptionPane.showMessageDialog(this, "이미 처리된 신청입니다.");
                    }
                    reload();
                });
    }

    /** DB 작업은 백그라운드에서 실행하고 결과는 화면 스레드에서 반영한다. */
    private <T> void runTask(
            String message, Callable<T> task, Consumer<T> onSuccess
    ) {
        if (busy) {
            return;
        }

        busy = true;
        statusLabel.setText(message);
        updateButtons();

        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return task.call();
            }

            @Override
            protected void done() {
                T result;
                try {
                    result = get();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    statusLabel.setText("작업 결과 확인이 중단됐습니다.");
                    return;
                } catch (ExecutionException exception) {
                    statusLabel.setText("DB 작업에 실패했습니다.");
                    JOptionPane.showMessageDialog(
                            LeaveApprovalPanel.this,
                            "휴가 신청을 처리하지 못했습니다. DB 연결과 테이블을 확인하세요.",
                            "휴가 승인 오류", JOptionPane.ERROR_MESSAGE
                    );
                    return;
                } finally {
                    busy = false;
                    updateButtons();
                }

                onSuccess.accept(result);
            }
        }.execute();
    }

    private void updateButtons() {
        boolean selected = table.getSelectedRow() >= 0;
        refreshButton.setEnabled(!busy);
        approveButton.setEnabled(!busy && selected);
        rejectButton.setEnabled(!busy && selected);
    }
}