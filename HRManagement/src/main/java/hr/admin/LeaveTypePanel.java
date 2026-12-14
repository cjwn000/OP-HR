package hr.admin;

import hr.dao.LeaveTypeDAO;
import hr.dto.LeaveTypeDTO;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.*;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.ExecutionException;

/**
 * ADM-09 휴가 유형 관리 화면. 유형명, 유급 여부, 연간 한도와 활성 상태를 관리한다. 연간 한도가 null이면 무제한으로 표시한다.
 */
public class LeaveTypePanel extends JPanel {

    private final LeaveTypeDAO dao = new LeaveTypeDAO();

    private final DefaultTableModel model = new DefaultTableModel(
            new String[]{"휴가 유형명", "유급 여부", "연간 한도", "상태"}, 0
    ) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }

        @Override
        public Class<?> getColumnClass(int column) {
            return column == 2 ? BigDecimal.class : String.class;
        }
    };

    private final JTable table = new JTable(model);
    private final JLabel statusLabel = new JLabel(" ");
    private final JButton refreshButton = new JButton("새로고침");
    private final JButton addButton = new JButton("신규 등록");
    private final JButton editButton = new JButton("수정");
    private final JButton activeButton = new JButton("상태 변경");

    private List<LeaveTypeDTO> types = List.of();
    private boolean busy;

    /** 표와 하단 작업 버튼을 배치하고 화면 이벤트를 연결한다. */
    public LeaveTypePanel() {
        setLayout(new BorderLayout(0, 8));
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        table.setAutoCreateRowSorter(true);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFillsViewportHeight(true);
        table.getColumnModel().getColumn(2).setCellRenderer(
                new javax.swing.table.DefaultTableCellRenderer() {
                    @Override
                    protected void setValue(Object value) {
                        setText(value instanceof BigDecimal limit
                                ? limit.stripTrailingZeros().toPlainString() + "일"
                                : "무제한");
                    }
                }
        );
        add(new JScrollPane(table), BorderLayout.CENTER);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(refreshButton);
        buttons.add(addButton);
        buttons.add(editButton);
        buttons.add(activeButton);

        JPanel footer = new JPanel(new BorderLayout());
        footer.add(statusLabel, BorderLayout.CENTER);
        footer.add(buttons, BorderLayout.EAST);
        add(footer, BorderLayout.SOUTH);

        refreshButton.addActionListener(event -> loadLeaveTypes());
        addButton.addActionListener(event -> showForm(null));
        editButton.addActionListener(event -> {
            LeaveTypeDTO selected = selectedType();
            if (selected != null) {
                showForm(selected);
            }
        });
        activeButton.addActionListener(event -> changeActiveStatus());

        table.getSelectionModel().addListSelectionListener(event -> updateButtons());
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (SwingUtilities.isLeftMouseButton(event)
                        && event.getClickCount() == 2
                        && table.rowAtPoint(event.getPoint()) >= 0
                        && editButton.isEnabled()) {
                    editButton.doClick();
                }
            }
        });

        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent event) {
                loadLeaveTypes();
            }
        });

        updateButtons();
    }

    /** 휴가 유형 목록을 백그라운드에서 조회한다. */
    public void loadLeaveTypes() {
        runDatabaseTask("휴가 유형을 불러오는 중...", dao::findAll);
    }

    /** 선택한 항목이 없으면 등록 폼을, 항목이 있으면 기존 값을 채운 수정 폼을 연다. */
    private void showForm(LeaveTypeDTO current) {
        boolean inserting = current == null;
        JTextField nameField = new JTextField(
                inserting ? "" : current.leaveName(), 18
        );
        JCheckBox paidBox = new JCheckBox("유급", !inserting && current.paid());
        JTextField limitField = new JTextField(
                inserting || current.annualLimit() == null
                        ? "" : current.annualLimit().toPlainString(), 10
        );

        JPanel form = new JPanel(new GridLayout(0, 2, 8, 8));
        form.add(new JLabel("휴가 유형명"));
        form.add(nameField);
        form.add(new JLabel("유급 여부"));
        form.add(paidBox);
        form.add(new JLabel("연간 한도(일), 빈칸은 무제한"));
        form.add(limitField);

        while (JOptionPane.showConfirmDialog(
                this, form, inserting ? "휴가 유형 등록" : "휴가 유형 수정",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE
        ) == JOptionPane.OK_OPTION) {
            String name = nameField.getText().strip();
            String limitText = limitField.getText().strip();

            if (name.isEmpty() || name.codePointCount(0, name.length()) > 50) {
                JOptionPane.showMessageDialog(this, "휴가 유형명을 1~50자로 입력하세요.");
                continue;
            }
            if (!limitText.isEmpty() && !limitText.matches("[0-9]{1,4}(\\.[0-9])?")) {
                JOptionPane.showMessageDialog(
                        this, "연간 한도는 0~9999.9일로 입력하세요. 예: 15 또는 15.5"
                );
                continue;
            }

            BigDecimal limit = limitText.isEmpty() ? null : new BigDecimal(limitText);
            LeaveTypeDTO type = new LeaveTypeDTO(
                    inserting ? 0 : current.leaveTypeId(),
                    name, paidBox.isSelected(), limit, inserting || current.active()
            );

            runDatabaseTask("휴가 유형을 저장하는 중...", () -> {
                dao.save(type);
                return dao.findAll();
            });
            return;
        }
    }

    /** 선택한 항목의 비활성화 또는 재활성화를 확인한 뒤 DB에 반영한다. */
    private void changeActiveStatus() {
        LeaveTypeDTO type = selectedType();
        if (type == null) {
            return;
        }

        boolean active = !type.active();
        String action = active ? "재활성화" : "비활성화";
        int choice = JOptionPane.showConfirmDialog(
                this,
                "'" + type.leaveName() + "' 유형을 " + action + "할까요?",
                "휴가 유형 " + action,
                JOptionPane.YES_NO_OPTION
        );

        if (choice == JOptionPane.YES_OPTION) {
            runDatabaseTask("휴가 유형 상태를 변경하는 중...", () -> {
                dao.setActive(type.leaveTypeId(), active);
                return dao.findAll();
            });
        }
    }

    /** 정렬된 표의 선택 행을 모델 행으로 변환해 휴가 유형 DTO를 반환한다. */
    private LeaveTypeDTO selectedType() {
        int row = table.getSelectedRow();
        return row < 0 ? null : types.get(table.convertRowIndexToModel(row));
    }

    /** DB 작업을 백그라운드에서 실행하고 완료 후 표 또는 오류 메시지를 갱신한다. */
    private void runDatabaseTask(String message, DatabaseTask task) {
        if (busy) {
            return;
        }

        busy = true;
        statusLabel.setText(message);
        updateButtons();

        new SwingWorker<List<LeaveTypeDTO>, Void>() {
            @Override
            protected List<LeaveTypeDTO> doInBackground() throws SQLException {
                return task.run();
            }

            @Override
            protected void done() {
                try {
                    List<LeaveTypeDTO> refreshed = get();
                    table.clearSelection();
                    model.setRowCount(0);
                    types = refreshed;

                    for (LeaveTypeDTO type : types) {
                        model.addRow(new Object[]{
                                type.leaveName(),
                                type.paid() ? "유급" : "무급",
                                type.annualLimit(),
                                type.active() ? "활성" : "비활성"
                        });
                    }

                    statusLabel.setText("전체 " + types.size() + "개 휴가 유형");
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    statusLabel.setText("작업 결과 확인이 중단됐습니다.");
                } catch (ExecutionException exception) {
                    Throwable cause = exception.getCause();
                    String detail = cause instanceof SQLException sql
                            && sql.getErrorCode() == 1062
                            ? "이미 등록된 휴가 유형명입니다."
                            : "DB 작업 결과를 확인하지 못했습니다. 새로고침해 주세요.";
                    statusLabel.setText(detail);
                    JOptionPane.showMessageDialog(
                            LeaveTypePanel.this, detail, "휴가 유형 관리 오류",
                            JOptionPane.ERROR_MESSAGE
                    );
                } finally {
                    busy = false;
                    updateButtons();
                }
            }
        }.execute();
    }

    /** DB 작업 진행 여부와 선택 행에 따라 버튼 사용 가능 상태를 갱신한다. */
    private void updateButtons() {
        LeaveTypeDTO selected = selectedType();

        refreshButton.setEnabled(!busy);
        addButton.setEnabled(!busy);
        editButton.setEnabled(!busy && selected != null);
        activeButton.setEnabled(!busy && selected != null);
        activeButton.setText(selected == null ? "상태 변경"
                : selected.active() ? "비활성화" : "재활성화");
    }

    @FunctionalInterface
    private interface DatabaseTask {
        List<LeaveTypeDTO> run() throws SQLException;
    }

}