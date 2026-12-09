package hr.admin;

import hr.dto.LeaveApprovalDTO;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.event.HierarchyEvent;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

/**
 * ADM-12 휴가 승인 화면.
 *
 * 승인 대기 중인 휴가 신청의 직원명, 유형, 기간, 사유를 표시한다.
 * 관리자가 선택한 신청의 승인·반려를 서비스에 요청한다.
 */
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

        @Override
        public Class<?> getColumnClass(int column) {
            // 시작일과 종료일은 날짜 기준으로 정렬한다.
            return column == 2 || column == 3 ? LocalDate.class : String.class;
        }
    };

    private final JTable table = new JTable(model);
    private final JButton refreshButton = new JButton("새로고침");
    private final JButton approveButton = new JButton("승인");
    private final JButton rejectButton = new JButton("반려");
    private final JLabel statusLabel = new JLabel(" ");

    private List<LeaveApprovalDTO> requests = List.of();
    private boolean busy;

    /**
     * 휴가 승인 화면을 구성한다.
     *
     * @param approverId 로그인한 관리자의 직원 ID
     */
    public LeaveApprovalPanel(int approverId) {
        this.approverId = approverId;

        setLayout(new BorderLayout(0, 8));
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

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

        // 관리자 메뉴에서 화면이 표시되면 대기 목록을 자동으로 조회한다.
        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0
                    && isShowing()) {
                reload();
            }
        });

        updateButtons();
    }

    /** 서비스에서 승인 대기 목록을 조회해 표와 건수를 갱신한다. */
    public void reload() {
        runTask(
                "휴가 신청을 불러오는 중...",
                "휴가 신청 목록을 불러오지 못했습니다.",
                service::findPending,
                this::showRequests
        );
    }

    /** 조회한 신청을 표의 각 행에 표시한다. */
    private void showRequests(List<LeaveApprovalDTO> loaded) {
        table.clearSelection();
        model.setRowCount(0);
        requests = loaded;

        for (LeaveApprovalDTO request : requests) {
            model.addRow(new Object[]{
                    request.employeeName(),
                    request.leaveName(),
                    request.startDate(),
                    request.endDate(),
                    request.reason()
            });
        }

        statusLabel.setText("승인 대기 " + requests.size() + "건");
    }

    /** 선택한 신청의 승인·반려 여부를 확인하고 서비스에 처리를 요청한다. */
    private void decide(boolean approve) {
        int viewRow = table.getSelectedRow();
        if (busy || viewRow < 0) {
            return;
        }

        // 정렬 후에도 선택한 행의 실제 신청 ID를 사용한다.
        int modelRow = table.convertRowIndexToModel(viewRow);
        LeaveApprovalDTO request = requests.get(modelRow);

        String action = approve ? "승인" : "반려";
        String message = request.employeeName() + "님의 " + request.leaveName()
                + " 신청을 " + action + "할까요?\n"
                + request.startDate() + " ~ " + request.endDate();

        int choice = JOptionPane.showConfirmDialog(
                this, message, "휴가 " + action, JOptionPane.YES_NO_OPTION
        );

        if (choice != JOptionPane.YES_OPTION) {
            return;
        }

        runTask(
                "휴가 신청을 처리하는 중...",
                "휴가 신청을 " + action + "하지 못했습니다.",
                () -> service.decide(request.id(), approverId, approve),
                changed -> {
                    if (!changed) {
                        JOptionPane.showMessageDialog(
                                this, "이미 처리됐거나 존재하지 않는 신청입니다."
                        );
                    }
                    reload();
                }
        );
    }

    /** DB 작업을 백그라운드에서 실행하고 결과를 Swing 화면에 반영한다. */
    private <T> void runTask(
            String progressMessage,
            String failureMessage,
            Callable<T> task,
            Consumer<T> onSuccess
    ) {
        if (busy) {
            return;
        }

        busy = true;
        statusLabel.setText(progressMessage);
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
                    statusLabel.setText(failureMessage);
                    JOptionPane.showMessageDialog(
                            LeaveApprovalPanel.this,
                            failureMessage,
                            "휴가 승인 화면 오류",
                            JOptionPane.ERROR_MESSAGE
                    );
                    return;
                } finally {
                    // 승인·반려 성공 후 목록 조회를 다시 시작할 수 있게 한다.
                    busy = false;
                    updateButtons();
                }

                onSuccess.accept(result);
            }
        }.execute();
    }

    /** 신청을 선택했고 DB 작업 중이 아닐 때 승인·반려 버튼을 활성화한다. */
    private void updateButtons() {
        boolean canDecide = !busy && table.getSelectedRow() >= 0;
        refreshButton.setEnabled(!busy);
        approveButton.setEnabled(canDecide);
        rejectButton.setEnabled(canDecide);
    }
}