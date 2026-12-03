package hr.admin;

import hr.dao.PositionPanelDAO;
import hr.dto.PositionPanelDTO;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.ExecutionException;

/**
 * ADM-06 직급 관리 화면. 직급명, 기준 기본급, 설명을 등록·수정하고 활성 상태를 관리한다.
 */
public class PositionPanel extends JPanel {

    private final PositionPanelDAO positionDAO = new PositionPanelDAO();
    private List<PositionPanelDTO> positions = List.of();

    private final DefaultTableModel tableModel = new DefaultTableModel(
            new String[]{"직급명", "기준 기본급", "설명", "상태"}, 0
    ) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }

        @Override
        public Class<?> getColumnClass(int column) {
            return column == 1 ? BigDecimal.class : String.class;
        }
    };

    private final JTable table = new JTable(tableModel);
    private final JLabel statusLabel = new JLabel("직급 정보를 불러올 준비가 됐습니다.");
    private final JButton reloadButton = new JButton("새로고침");
    private final JButton addButton = new JButton("신규 등록");
    private final JButton editButton = new JButton("수정");
    private final JButton activeButton = new JButton("활성 상태 변경");

    private boolean busy;

    /** 표와 하단 작업 버튼을 배치하고 화면 이벤트를 연결한다. */
    public PositionPanel() {
        setLayout(new BorderLayout(0, 8));
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        table.setAutoCreateRowSorter(true);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFillsViewportHeight(true);
        add(new JScrollPane(table), BorderLayout.CENTER);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(reloadButton);
        buttons.add(addButton);
        buttons.add(editButton);
        buttons.add(activeButton);

        JPanel footer = new JPanel(new BorderLayout());
        footer.add(statusLabel, BorderLayout.CENTER);
        footer.add(buttons, BorderLayout.EAST);
        add(footer, BorderLayout.SOUTH);

        reloadButton.addActionListener(event -> loadPositions());
        addButton.addActionListener(event -> showForm(null));
        editButton.addActionListener(event -> showForm(selectedPosition()));
        activeButton.addActionListener(event -> changeActiveStatus());
        table.getSelectionModel().addListSelectionListener(event -> updateButtons());

        // 관리자 메인 프레임의 카드에서 이 화면을 열 때 조회합니다.
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent event) {
                loadPositions();
            }
        });

        updateButtons();
    }

    /** 직급 목록을 백그라운드에서 조회한다. */
    public void loadPositions() {
        runDatabaseTask("직급 목록을 불러오는 중...", positionDAO::findAll);
    }

    /** 선택한 항목이 없으면 등록 폼을, 항목이 있으면 기존 값을 채운 수정 폼을 연다. */
    private void showForm(PositionPanelDTO current) {
        boolean registering = current == null;

        JTextField nameField = new JTextField(
                registering ? "" : current.positionName(), 18
        );
        JTextField salaryField = new JTextField(
                registering || current.baseSalary() == null
                        ? "" : current.baseSalary().toPlainString(), 18
        );
        JTextField descriptionField = new JTextField(
                registering || current.description() == null
                        ? "" : current.description(), 18
        );

        JPanel form = new JPanel(new GridLayout(0, 2, 8, 8));
        form.add(new JLabel("직급명"));
        form.add(nameField);
        form.add(new JLabel("기준 기본급 (선택)"));
        form.add(salaryField);
        form.add(new JLabel("설명 (선택)"));
        form.add(descriptionField);

        while (JOptionPane.showConfirmDialog(
                this,
                form,
                registering ? "직급 등록" : "직급 수정",
                JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE
        ) == JOptionPane.OK_OPTION) {

            try {
                String name = nameField.getText().strip();
                if (name.isEmpty() || name.length() > 50) {
                    throw new IllegalArgumentException("직급명을 1~50자로 입력하세요.");
                }

                BigDecimal salary = parseSalary(salaryField.getText().strip());
                String description = descriptionField.getText().strip();

                PositionPanelDTO position = new PositionPanelDTO(
                        registering ? 0 : current.positionId(),
                        name,
                        salary,
                        description.isEmpty() ? null : description,
                        registering || current.active()
                );

                runDatabaseTask("직급을 저장하는 중...", () -> {
                    positionDAO.save(position);
                    return positionDAO.findAll();
                });
                return;
            } catch (IllegalArgumentException exception) {
                JOptionPane.showMessageDialog(this, exception.getMessage());
            }
        }
    }

    /** 선택 입력인 기준 기본급을 DECIMAL(12,2) 범위에 맞춰 검사한다. */
    private BigDecimal parseSalary(String value) {
        if (value.isEmpty()) {
            return null;
        }

        // 계획서의 DECIMAL(12,2) 기준입니다.
        if (!value.matches("[0-9]{1,10}(\\.[0-9]{1,2})?")) {
            throw new IllegalArgumentException(
                    "기준 기본급은 정수 10자리, 소수 2자리 이내로 입력하세요."
            );
        }
        return new BigDecimal(value);
    }

    /** 선택한 항목의 비활성화 또는 재활성화를 확인한 뒤 DB에 반영한다. */
    private void changeActiveStatus() {
        PositionPanelDTO position = selectedPosition();
        if (position == null) {
            return;
        }

        boolean activate = !position.active();
        String action = activate ? "재활성화" : "비활성화";
        String message = "'" + position.positionName() + "' 직급을 "
                + action + "할까요?";

        if (!activate) {
            message += "\n기존 직원의 직급은 유지되며, 신규 선택 목록에서 제외됩니다.";
        }

        int choice = JOptionPane.showConfirmDialog(
                this, message, "직급 " + action, JOptionPane.YES_NO_OPTION
        );
        if (choice != JOptionPane.YES_OPTION) {
            return;
        }

        runDatabaseTask("직급 상태를 변경하는 중...", () -> {
            positionDAO.setActive(position.positionId(), activate);
            return positionDAO.findAll();
        });
    }

    /** 정렬된 표의 선택 행을 모델 행으로 변환해 직급 DTO를 반환한다. */
    private PositionPanelDTO selectedPosition() {
        int viewRow = table.getSelectedRow();
        return viewRow < 0
                ? null : positions.get(table.convertRowIndexToModel(viewRow));
    }

    /** DB 작업을 백그라운드에서 실행하고 완료 후 표 또는 오류 메시지를 갱신한다. */
    private void runDatabaseTask(String message, PositionTask task) {
        if (busy) {
            return;
        }

        busy = true;
        statusLabel.setText(message);
        updateButtons();

        new SwingWorker<List<PositionPanelDTO>, Void>() {
            @Override
            protected List<PositionPanelDTO> doInBackground() throws SQLException {
                return task.run();
            }

            @Override
            protected void done() {
                try {
                    List<PositionPanelDTO> refreshed = get();
                    table.clearSelection();
                    tableModel.setRowCount(0);
                    positions = refreshed;

                    for (PositionPanelDTO position : positions) {
                        tableModel.addRow(new Object[]{
                                position.positionName(),
                                position.baseSalary(),
                                position.description(),
                                position.active() ? "활성" : "비활성"
                        });
                    }

                    statusLabel.setText("전체 " + positions.size() + "개 직급");
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    statusLabel.setText("작업 결과 확인이 중단됐습니다.");
                } catch (ExecutionException exception) {
                    statusLabel.setText("작업 결과를 확인하지 못했습니다. 새로고침해 주세요.");

                    Throwable cause = exception.getCause();
                    String detail = cause instanceof SQLException sql
                            && sql.getErrorCode() == 1062
                            ? "이미 등록된 직급명입니다."
                            : "DB 작업 또는 목록 조회에 실패했습니다.";
                    JOptionPane.showMessageDialog(
                            PositionPanel.this, detail, "직급 관리 오류",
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
        reloadButton.setEnabled(!busy);
        addButton.setEnabled(!busy);

        PositionPanelDTO position = selectedPosition();
        editButton.setEnabled(!busy && position != null);
        activeButton.setEnabled(!busy && position != null);
        activeButton.setText(position == null ? "활성 상태 변경"
                : position.active() ? "비활성화" : "재활성화");
    }

    @FunctionalInterface
    private interface PositionTask {
        List<PositionPanelDTO> run() throws SQLException;
    }

}