package hr.admin;

import hr.dao.DepartmentDAO;
import hr.dto.DepartmentDTO;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.HierarchyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.ExecutionException;

/**
 * ADM-05 부서 관리 화면.
 *
 * 부서 목록을 표시하고 등록·수정·활성 상태 변경을 처리한다.
 * DB 작업은 백그라운드에서 실행하고 완료 후 목록을 갱신한다.
 */
public class DepartmentPanel extends JPanel {

    private final DepartmentDAO dao = new DepartmentDAO();
    private List<DepartmentDTO> departments = List.of();
    private boolean busy;

    private final DefaultTableModel model = new DefaultTableModel(
            new String[]{"부서명", "설명", "상태"}, 0
    ) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };

    private final JTable table = new JTable(model);
    private final JLabel statusLabel = new JLabel(" ");
    private final JButton refreshButton = new JButton("새로고침");
    private final JButton addButton = new JButton("신규 등록");
    private final JButton editButton = new JButton("수정");
    private final JButton activeButton = new JButton("상태 변경");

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

        // 더블클릭한 행을 선택하고 수정 버튼과 같은 동작을 실행한다.
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                int row = table.rowAtPoint(event.getPoint());
                if (!busy && row >= 0 && event.getClickCount() == 2
                        && SwingUtilities.isLeftMouseButton(event)) {
                    table.setRowSelectionInterval(row, row);
                    editButton.doClick();
                }
            }
        });

        // 관리자 메뉴에서 부서 화면이 표시되면 목록을 자동으로 조회한다.
        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0
                    && isShowing()) {
                loadDepartments();
            }
        });

        updateButtons();
    }

    /** DB에 저장된 전체 부서를 조회한다. */
    public void loadDepartments() {
        runTask("부서 목록을 불러오는 중...", dao::findAll);
    }

    /** 신규 등록이면 빈 폼을 열고, 수정이면 선택한 부서의 값을 채운다. */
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

            runTask("부서를 저장하는 중...", () -> {
                dao.save(department);
                return dao.findAll();
            });
            return;
        }
    }

    /** 상태 변경을 확인한 뒤 DAO에 저장을 요청한다. */
    private void changeActiveStatus() {
        DepartmentDTO department = selectedDepartment();
        if (department == null) {
            return;
        }

        boolean activate = !department.active();
        String action = activate ? "재활성화" : "비활성화";

        int choice = JOptionPane.showConfirmDialog(
                this,
                "'" + department.deptName() + "' 부서를 " + action + "할까요?",
                "부서 상태 변경",
                JOptionPane.YES_NO_OPTION
        );

        if (choice == JOptionPane.YES_OPTION) {
            runTask("부서 상태를 변경하는 중...", () -> {
                dao.setActive(department.deptId(), activate);
                return dao.findAll();
            });
        }
    }

    /** 정렬된 표의 선택 행을 원본 모델 행으로 변환한다. */
    private DepartmentDTO selectedDepartment() {
        int row = table.getSelectedRow();
        return row < 0 ? null : departments.get(table.convertRowIndexToModel(row));
    }

    /** 조회와 저장을 백그라운드에서 처리하고 결과를 표에 반영한다. */
    private void runTask(String message, DepartmentTask task) {
        if (busy) {
            return;
        }

        busy = true;
        statusLabel.setText(message);
        updateButtons();

        new SwingWorker<List<DepartmentDTO>, Void>() {
            @Override
            protected List<DepartmentDTO> doInBackground() throws SQLException {
                return task.run();
            }

            @Override
            protected void done() {
                try {
                    showDepartments(get());
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    statusLabel.setText("작업 결과 확인이 중단됐습니다.");
                } catch (ExecutionException exception) {
                    showError(exception.getCause());
                } finally {
                    busy = false;
                    updateButtons();
                }
            }
        }.execute();
    }

    private void showDepartments(List<DepartmentDTO> refreshed) {
        table.clearSelection();
        model.setRowCount(0);
        departments = refreshed;

        for (DepartmentDTO department : departments) {
            model.addRow(new Object[]{
                    department.deptName(),
                    department.description(),
                    department.active() ? "활성" : "비활성"
            });
        }

        statusLabel.setText("전체 " + departments.size() + "개 부서");
    }

    /** 비활성화가 차단됐거나 부서명이 중복됐을 때 이유를 표시한다. */
    private void showError(Throwable cause) {
        String detail = "DB 작업 결과를 확인하지 못했습니다. 새로고침해 주세요.";
        int messageType = JOptionPane.ERROR_MESSAGE;

        if (cause instanceof SQLException sql) {
            if ("45000".equals(sql.getSQLState()) && sql.getErrorCode() == 0) {
                detail = sql.getMessage();
                messageType = JOptionPane.WARNING_MESSAGE;
            } else if (sql.getErrorCode() == 1062) {
                detail = "이미 등록된 부서명입니다.";
            }
        }

        statusLabel.setText(detail);
        JOptionPane.showMessageDialog(this, detail, "부서 관리", messageType);
    }

    private void updateButtons() {
        DepartmentDTO selected = selectedDepartment();
        refreshButton.setEnabled(!busy);
        addButton.setEnabled(!busy);
        editButton.setEnabled(!busy && selected != null);
        activeButton.setEnabled(!busy && selected != null);
        activeButton.setText(selected == null ? "상태 변경"
                : selected.active() ? "비활성화" : "재활성화");
    }

    @FunctionalInterface
    private interface DepartmentTask {
        List<DepartmentDTO> run() throws SQLException;
    }
}