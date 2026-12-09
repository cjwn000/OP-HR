package hr.admin;

import hr.dto.LeaveApprovalDTO;
import hr.dto.LeaveApprovalHistoryDTO;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.event.HierarchyEvent;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

/**
 * ADM-12 휴가 승인 화면.
 *
 * 승인 대기 탭에서 신청을 승인하거나 반려한다.
 * 승인·반려 내역 탭에서 처리 결과, 처리자, 처리 시각을 조회한다.
 */
public class LeaveApprovalPanel extends JPanel {

    private final LeaveApprovalService service = new LeaveApprovalService();
    private final int approverId;

    private final JTabbedPane tabs = new JTabbedPane();

    private final DefaultTableModel pendingModel = new DefaultTableModel(
            new String[]{"직원 이름", "휴가 유형", "시작일", "종료일", "신청 사유"}, 0
    ) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }

        @Override
        public Class<?> getColumnClass(int column) {
            return column == 2 || column == 3 ? LocalDate.class : String.class;
        }
    };

    private final DefaultTableModel historyModel = new DefaultTableModel(
            new String[]{
                    "직원 이름", "휴가 유형", "시작일", "종료일",
                    "신청 사유", "처리 결과", "처리자", "처리 시각"
            }, 0
    ) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }

        @Override
        public Class<?> getColumnClass(int column) {
            return switch (column) {
                case 2, 3 -> LocalDate.class;
                case 7 -> LocalDateTime.class;
                default -> String.class;
            };
        }
    };

    private final JTable pendingTable = new JTable(pendingModel);
    private final JButton refreshButton = new JButton("새로고침");
    private final JButton approveButton = new JButton("승인");
    private final JButton rejectButton = new JButton("반려");
    private final JLabel statusLabel = new JLabel(" ");

    private List<LeaveApprovalDTO> pendingRequests = List.of();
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

        pendingTable.setAutoCreateRowSorter(true);
        pendingTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        pendingTable.setFillsViewportHeight(true);

        JTable historyTable = new JTable(historyModel);
        historyTable.setAutoCreateRowSorter(true);
        historyTable.setFillsViewportHeight(true);

        tabs.addTab("승인 대기", new JScrollPane(pendingTable));
        tabs.addTab("승인·반려 내역", new JScrollPane(historyTable));
        add(tabs, BorderLayout.CENTER);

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
        pendingTable.getSelectionModel().addListSelectionListener(event -> updateButtons());
        tabs.addChangeListener(event -> reload());

        // 관리자 메뉴에서 화면을 열면 현재 선택된 탭을 조회한다.
        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0
                    && isShowing()) {
                reload();
            }
        });

        updateButtons();
    }

    /** 현재 탭에 해당하는 데이터를 조회한다. */
    public void reload() {
        if (tabs.getSelectedIndex() == 0) {
            runTask(
                    "휴가 신청을 불러오는 중...",
                    "휴가 신청 목록을 불러오지 못했습니다.",
                    service::findPending,
                    this::showPending
            );
        } else {
            runTask(
                    "처리 내역을 불러오는 중...",
                    "처리 내역을 불러오지 못했습니다.",
                    service::findHistory,
                    this::showHistory
            );
        }
    }

    /** 대기 신청을 표에 표시하고 선택 행에서 사용할 원본 목록을 보관한다. */
    private void showPending(List<LeaveApprovalDTO> requests) {
        pendingTable.clearSelection();
        pendingModel.setRowCount(0);
        pendingRequests = requests;

        for (LeaveApprovalDTO request : pendingRequests) {
            pendingModel.addRow(new Object[]{
                    request.employeeName(),
                    request.leaveName(),
                    request.startDate(),
                    request.endDate(),
                    request.reason()
            });
        }

        statusLabel.setText("승인 대기 " + pendingRequests.size() + "건");
    }

    /** 승인 및 반려 결과를 조회 전용 표에 표시한다. */
    private void showHistory(List<LeaveApprovalHistoryDTO> history) {
        historyModel.setRowCount(0);

        for (LeaveApprovalHistoryDTO request : history) {
            historyModel.addRow(new Object[]{
                    request.employeeName(),
                    request.leaveName(),
                    request.startDate(),
                    request.endDate(),
                    request.reason(),
                    "APPROVED".equals(request.status()) ? "승인" : "반려",
                    request.approverName(),
                    request.processedAt()
            });
        }

        statusLabel.setText("승인·반려 내역 " + history.size() + "건");
    }

    /** 선택한 신청의 처리 여부를 확인하고 서비스에 승인 또는 반려를 요청한다. */
    private void decide(boolean approve) {
        int viewRow = pendingTable.getSelectedRow();
        if (busy || tabs.getSelectedIndex() != 0 || viewRow < 0) {
            return;
        }

        // 정렬한 뒤에도 선택한 신청의 실제 ID로 처리한다.
        int modelRow = pendingTable.convertRowIndexToModel(viewRow);
        LeaveApprovalDTO request = pendingRequests.get(modelRow);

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

    /** DB 작업은 백그라운드에서 실행하고, 결과는 Swing 화면 스레드에서 반영한다. */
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
                    busy = false;
                    updateButtons();
                }

                onSuccess.accept(result);
            }
        }.execute();
    }

    /** 대기 탭에서 신청을 선택했을 때 승인·반려 버튼을 활성화한다. */
    private void updateButtons() {
        boolean canDecide = !busy
                && tabs.getSelectedIndex() == 0
                && pendingTable.getSelectedRow() >= 0;

        tabs.setEnabled(!busy);
        refreshButton.setEnabled(!busy);
        approveButton.setEnabled(canDecide);
        rejectButton.setEnabled(canDecide);
    }
}