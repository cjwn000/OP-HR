package hr.admin;

import hr.dao.DepartmentDAO;
import hr.dto.DepartmentDTO;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.ExecutionException;

public class DepartmentPanel extends JPanel {

    private final DepartmentDAO departmentDAO = new DepartmentDAO();

    private final DefaultTableModel tableModel = new DefaultTableModel(
            new String[]{"부서명", "설명", "상태"}, 0
    ) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };

    private final JTable table = new JTable(tableModel);
    private final JLabel statusLabel = new JLabel(" ");
    private final JButton refreshButton = new JButton("새로고침");
    private final JButton addButton = new JButton("신규 등록");
    private final JButton editButton = new JButton("수정");
    private final JButton activeButton = new JButton("활성 상태 변경");

    private List<DepartmentDTO> departments = List.of();
    private boolean busy;

    public DepartmentPanel() {
        setLayout(new BorderLayout(0, 8));
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        table.setAutoCreateRowSorter(true);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFillsViewportHeight(true);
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

        refreshButton.addActionListener(event -> loadDepartments());
        addButton.addActionListener(event -> showForm(null));
        editButton.addActionListener(event -> {
            DepartmentDTO department = selectedDepartment();
            if (department != null) {
                showForm(department);
            }
        });
        activeButton.addActionListener(event -> changeActiveStatus());
        table.getSelectionModel().addListSelectionListener(event -> updateButtons());

        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent event) {
                loadDepartments();
            }
        });

        updateButtons();
    }

    public void loadDepartments() {
        runDatabaseTask("부서 목록을 불러오는 중...", () -> {});
    }

    private void showForm(DepartmentDTO current) {
        boolean registering = current == null;

        JTextField nameField = new JTextField(
                registering ? "" : current.deptName(), 22
        );
        JTextArea descriptionField = new JTextArea(3, 22);
        descriptionField.setLineWrap(true);
        descriptionField.setWrapStyleWord(true);

        if (!registering) {
            descriptionField.setText(current.description());
        }

        JPanel fields = new JPanel(new GridLayout(0, 1, 0, 4));
        fields.add(new JLabel("부서명"));
        fields.add(nameField);
        fields.add(new JLabel("설명 (선택)"));

        JPanel form = new JPanel(new BorderLayout(0, 4));
        form.add(fields, BorderLayout.NORTH);
        form.add(new JScrollPane(descriptionField), BorderLayout.CENTER);

        while (JOptionPane.showConfirmDialog(
                this, form, registering ? "부서 등록" : "부서 수정",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE
        ) == JOptionPane.OK_OPTION) {

            String name = nameField.getText().strip();
            if (name.isEmpty() || name.codePointCount(0, name.length()) > 50) {
                JOptionPane.showMessageDialog(this, "부서명을 1~50자로 입력하세요.");
                continue;
            }

            String description = descriptionField.getText().strip();
            DepartmentDTO department = new DepartmentDTO(
                    registering ? 0 : current.deptId(),
                    name,
                    description.isEmpty() ? null : description,
                    registering || current.active()
            );

            runDatabaseTask("부서를 저장하는 중...", () ->
                    departmentDAO.save(department));
            return;
        }
    }

    private void changeActiveStatus() {
        DepartmentDTO department = selectedDepartment();
        if (department == null) {
            return;
        }

        boolean activate = !department.active();
        String action = activate ? "재활성화" : "비활성화";
        String message = "'" + department.deptName() + "' 부서를 " + action + "할까요?";

        if (!activate) {
            message += "\n기존 직원의 부서 정보는 유지됩니다.";
        }

        int answer = JOptionPane.showConfirmDialog(
                this, message, "부서 " + action, JOptionPane.YES_NO_OPTION
        );

        if (answer == JOptionPane.YES_OPTION) {
            runDatabaseTask("부서 상태를 변경하는 중...", () ->
                    departmentDAO.setActive(department.deptId(), activate));
        }
    }

    private DepartmentDTO selectedDepartment() {
        int viewRow = table.getSelectedRow();
        if (viewRow < 0) {
            return null;
        }

        int modelRow = table.convertRowIndexToModel(viewRow);
        return departments.get(modelRow);
    }

    private void runDatabaseTask(String message, DatabaseChange change) {
        if (busy) {
            return;
        }

        busy = true;
        statusLabel.setText(message);
        updateButtons();

        new SwingWorker<List<DepartmentDTO>, Void>() {
            @Override
            protected List<DepartmentDTO> doInBackground() throws SQLException {
                change.run();
                return departmentDAO.findAll();
            }

            @Override
            protected void done() {
                try {
                    List<DepartmentDTO> refreshed = get();
                    table.clearSelection();
                    tableModel.setRowCount(0);
                    departments = refreshed;

                    for (DepartmentDTO department : departments) {
                        tableModel.addRow(new Object[]{
                                department.deptName(),
                                department.description(),
                                department.active() ? "활성" : "비활성"
                        });
                    }

                    statusLabel.setText("전체 " + departments.size() + "개 부서");
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    statusLabel.setText("작업 결과 확인이 중단됐습니다.");
                } catch (ExecutionException exception) {
                    Throwable cause = exception.getCause();
                    String detail = cause instanceof SQLException sql
                            && sql.getErrorCode() == 1062
                            ? "이미 등록된 부서명입니다."
                            : "DB 작업 또는 목록 조회에 실패했습니다. 새로고침으로 확인해 주세요.";

                    statusLabel.setText(detail);
                    JOptionPane.showMessageDialog(
                            DepartmentPanel.this, detail, "부서 관리 오류",
                            JOptionPane.ERROR_MESSAGE
                    );
                } finally {
                    busy = false;
                    updateButtons();
                }
            }
        }.execute();
    }

    private void updateButtons() {
        DepartmentDTO department = selectedDepartment();

        refreshButton.setEnabled(!busy);
        addButton.setEnabled(!busy);
        editButton.setEnabled(!busy && department != null);
        activeButton.setEnabled(!busy && department != null);

        if (department == null) {
            activeButton.setText("활성 상태 변경");
        } else {
            activeButton.setText(department.active() ? "비활성화" : "재활성화");
        }
    }

    @FunctionalInterface
    private interface DatabaseChange {
        void run() throws SQLException;
    }

    // IntelliJ에서 부서 관리 화면만 실행할 때 사용합니다.

}