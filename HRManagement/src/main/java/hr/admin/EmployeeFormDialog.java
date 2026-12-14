package hr.admin;

import hr.common.HashUtil;
import hr.dao.EmployeeDAO;
import hr.dao.EmployeeFormDAO;
import hr.dto.EmployeeDTO;
import hr.dto.EmployeeFormDTO;
import hr.dto.ReferenceOptionDTO;

import javax.swing.*;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.Window;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutionException;

/**
 * ADM-03 직원 등록·수정 모달 창.
 *
 * 직원 ID가 없으면 신규 등록 폼을 열고, ID가 있으면 기존 정보를 불러온다.
 * 기준정보는 이름으로 표시하고 저장할 때 참조 ID를 사용한다.
 * DB 조회와 저장은 SwingWorker에서 실행한다.
 */
public class EmployeeFormDialog extends JDialog {

    private final EmployeeDAO employeeDAO = new EmployeeDAO();
    private final EmployeeFormDAO formDAO = new EmployeeFormDAO();
    private final EmployeeService employeeService = new EmployeeService();

    private final JTextField employeeNoField = new JTextField(18);
    private final JTextField nameField = new JTextField(18);
    private final JTextField phoneField = new JTextField(18);
    private final JTextField emailField = new JTextField(18);
    private final JTextField hireDateField = new JTextField(18);
    private final JTextField contractStartField = new JTextField(18);
    private final JTextField contractEndField = new JTextField(18);

    // 신규 등록에서만 표시하는 항목
    private final JTextField baseSalaryField = new JTextField(18);
    private final JTextField usernameField = new JTextField(18);
    private final JPasswordField passwordField = new JPasswordField(18);

    private final JComboBox<ReferenceOptionDTO> departmentBox = new JComboBox<>();
    private final JComboBox<ReferenceOptionDTO> positionBox = new JComboBox<>();
    private final JComboBox<ReferenceOptionDTO> employmentTypeBox = new JComboBox<>();

    private final JButton saveButton = new JButton("저장");
    private final JButton cancelButton = new JButton("닫기");
    private final JLabel statusLabel = new JLabel("폼 정보를 불러오는 중...");
    private boolean saved;

    /**
     * 직원 ID에 따라 신규 등록 또는 수정 폼을 구성한다.
     *
     * @param owner 이 창을 연 상위 창
     * @param employeeId 수정할 직원 ID. 신규 등록이면 null
     */
    public EmployeeFormDialog(Window owner, Integer employeeId) {
        super(owner,
                employeeId == null ? "ADM-03 직원 등록" : "ADM-03 직원 수정",
                ModalityType.APPLICATION_MODAL);

        boolean registering = employeeId == null;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        employeeNoField.setEditable(registering);
        saveButton.setEnabled(false);

        JPanel form = new JPanel(new GridLayout(0, 2, 8, 8));
        addField(form, "사번", employeeNoField);
        addField(form, "이름", nameField);
        addField(form, "전화번호", phoneField);
        addField(form, "이메일", emailField);
        addField(form, "입사일 (YYYY-MM-DD)", hireDateField);
        addField(form, "계약 시작일 (선택)", contractStartField);
        addField(form, "계약 종료일 (선택)", contractEndField);
        addField(form, "부서", departmentBox);
        addField(form, "직급", positionBox);
        addField(form, "고용형태", employmentTypeBox);

        if (registering) {
            addField(form, "기본급 (시급제는 시급)", baseSalaryField);
            addField(form, "로그인 아이디", usernameField);
            addField(form, "초기 비밀번호", passwordField);
        }

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(cancelButton);
        buttons.add(saveButton);

        JPanel footer = new JPanel(new BorderLayout(8, 0));
        footer.add(statusLabel, BorderLayout.CENTER);
        footer.add(buttons, BorderLayout.EAST);

        JPanel content = new JPanel(new BorderLayout(0, 12));
        content.setBorder(BorderFactory.createEmptyBorder(14, 14, 14, 14));
        content.add(form, BorderLayout.CENTER);
        content.add(footer, BorderLayout.SOUTH);
        setContentPane(content);

        cancelButton.addActionListener(event -> dispose());
        saveButton.addActionListener(event -> saveForm(employeeId));
        getRootPane().setDefaultButton(saveButton);

        pack();
        setLocationRelativeTo(owner);
        loadForm(employeeId);
    }

    /** 저장에 성공했으면 true를 반환한다. 직원 목록의 갱신 여부에 사용한다. */
    public boolean isSaved() {
        return saved;
    }

    /** 수정할 직원과 콤보박스에 표시할 기준정보를 조회한다. */
    private void loadForm(Integer employeeId) {
        new SwingWorker<FormData, Void>() {
            @Override
            protected FormData doInBackground() throws SQLException {
                EmployeeFormDTO employee = null;

                if (employeeId != null) {
                    EmployeeDTO detail = employeeDAO.findById(employeeId);
                    if (detail == null || "RESIGNED".equals(detail.getStatus())) {
                        return null;
                    }
                    employee = EmployeeFormDTO.from(detail);
                }

                // 수정 시 기존 선택값도 조회한다. 신규 등록에서는 활성 항목만 조회한다.
                int deptId = employee == null ? 0 : employee.deptId();
                int positionId = employee == null ? 0 : employee.positionId();
                int typeId = employee == null ? 0 : employee.employmentTypeId();

                return new FormData(
                        employee,
                        formDAO.findDepartmentOptions(deptId),
                        formDAO.findPositionOptions(positionId),
                        formDAO.findEmploymentTypeOptions(typeId)
                );
            }

            @Override
            protected void done() {
                if (!isDisplayable()) {
                    return;
                }

                try {
                    FormData data = get();
                    if (data == null) {
                        statusLabel.setText("직원이 없거나 이미 퇴사 처리됐습니다.");
                        return;
                    }

                    fillForm(data);
                    if (data.departments().isEmpty()
                            || data.positions().isEmpty()
                            || data.employmentTypes().isEmpty()) {
                        statusLabel.setText("선택할 부서·직급·고용형태를 확인하세요.");
                        return;
                    }

                    statusLabel.setText("날짜를 YYYY-MM-DD 형식으로 입력하세요.");
                    saveButton.setEnabled(true);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    statusLabel.setText("조회가 중단됐습니다.");
                } catch (ExecutionException exception) {
                    statusLabel.setText("직원 정보 또는 기준정보를 불러오지 못했습니다.");
                }
            }
        }.execute();
    }

    /** 조회한 직원 정보와 기준정보 선택지를 폼에 반영한다. */
    private void fillForm(FormData data) {
        EmployeeFormDTO employee = data.employee();

        if (employee != null) {
            employeeNoField.setText(employee.employeeNo());
            nameField.setText(employee.name());
            phoneField.setText(employee.phone());
            emailField.setText(employee.email());
            hireDateField.setText(Objects.toString(employee.hireDate(), ""));
            contractStartField.setText(Objects.toString(employee.contractStart(), ""));
            contractEndField.setText(Objects.toString(employee.contractEnd(), ""));
        }

        setOptions(departmentBox, data.departments(),
                employee == null ? 0 : employee.deptId());
        setOptions(positionBox, data.positions(),
                employee == null ? 0 : employee.positionId());
        setOptions(employmentTypeBox, data.employmentTypes(),
                employee == null ? 0 : employee.employmentTypeId());
    }

    /** 입력값을 검증한 뒤 직원 ID에 따라 등록 또는 수정 작업을 실행한다. */
    private void saveForm(Integer employeeId) {
        try {
            EmployeeFormDTO employee = readForm(employeeId);

            if (employeeId == null) {
                registerEmployee(employee);
            } else {
                runSave(
                        "직원 정보를 저장하는 중...",
                        "수정할 직원을 찾지 못했거나 변경된 행이 없습니다.",
                        () -> formDAO.updateEmployee(employee)
                );
            }
        } catch (DateTimeParseException exception) {
            statusLabel.setText("날짜를 YYYY-MM-DD 형식으로 입력하세요.");
        } catch (NumberFormatException exception) {
            statusLabel.setText("기본급을 숫자로 입력하세요.");
        } catch (IllegalArgumentException exception) {
            statusLabel.setText(exception.getMessage());
        }
    }

    /** 등록 전용 항목을 검사하고 기존 등록 서비스에 전달한다. */
    private void registerEmployee(EmployeeFormDTO employee) {
        String username = usernameField.getText().strip();
        if (username.isEmpty()) {
            throw new IllegalArgumentException("로그인 아이디를 입력하세요.");
        }

        BigDecimal baseSalary = new BigDecimal(baseSalaryField.getText().strip());
        if (baseSalary.signum() < 0 || baseSalary.scale() > 2) {
            throw new IllegalArgumentException("기본급은 0 이상, 소수점 둘째 자리까지 입력하세요.");
        }

        char[] password = passwordField.getPassword();
        if (password.length == 0) {
            throw new IllegalArgumentException("초기 비밀번호를 입력하세요.");
        }

        runSave("직원을 등록하는 중...", "직원을 등록하지 못했습니다.", () -> {
            try {
                String passwordHash = HashUtil.sha256(new String(password));
                employeeService.register(
                        employee.toEmployeeDTO(), baseSalary, username, passwordHash
                );
                return true;
            } finally {
                Arrays.fill(password, '\0');
            }
        });
    }

    /** 저장 중에는 중복 요청을 막고, 저장에 성공하면 창을 닫는다. */
    private void runSave(String progressMessage, String noChangeMessage, SaveTask task) {
        saveButton.setEnabled(false);
        cancelButton.setEnabled(false);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        statusLabel.setText(progressMessage);

        new SwingWorker<Boolean, Void>() {
            @Override
            protected Boolean doInBackground() throws SQLException {
                return task.run();
            }

            @Override
            protected void done() {
                try {
                    saved = get();
                    if (saved) {
                        dispose();
                    } else {
                        statusLabel.setText(noChangeMessage);
                    }
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    statusLabel.setText("저장 결과 확인이 중단됐습니다.");
                } catch (ExecutionException exception) {
                    Throwable cause = exception.getCause();
                    if (cause instanceof SQLException sql && sql.getErrorCode() == 1062) {
                        statusLabel.setText("이미 등록된 사번 또는 로그인 아이디입니다.");
                    } else {
                        statusLabel.setText("저장에 실패했습니다. DB 연결과 입력값을 확인하세요.");
                    }
                } finally {
                    passwordField.setText("");
                    if (isDisplayable()) {
                        saveButton.setEnabled(true);
                        cancelButton.setEnabled(true);
                        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
                    }
                }
            }
        }.execute();
    }

    /** 공통 입력값을 검증하고 등록·수정에 사용할 DTO로 만든다. */
    private EmployeeFormDTO readForm(Integer employeeId) {
        String employeeNo = employeeNoField.getText().strip();
        String name = nameField.getText().strip();

        if (employeeNo.isEmpty() || name.isEmpty()) {
            throw new IllegalArgumentException("사번과 이름을 입력하세요.");
        }

        LocalDate hireDate = readDate(hireDateField);
        LocalDate contractStart = readDate(contractStartField);
        LocalDate contractEnd = readDate(contractEndField);

        if (hireDate == null) {
            throw new IllegalArgumentException("입사일을 입력하세요.");
        }
        if (contractStart != null && contractEnd != null
                && contractEnd.isBefore(contractStart)) {
            throw new IllegalArgumentException("계약 종료일은 시작일보다 빠를 수 없습니다.");
        }

        ReferenceOptionDTO department = (ReferenceOptionDTO) departmentBox.getSelectedItem();
        ReferenceOptionDTO position = (ReferenceOptionDTO) positionBox.getSelectedItem();
        ReferenceOptionDTO employment = (ReferenceOptionDTO) employmentTypeBox.getSelectedItem();

        if (department == null || position == null || employment == null) {
            throw new IllegalArgumentException("부서·직급·고용형태를 선택하세요.");
        }

        return new EmployeeFormDTO(
                employeeId == null ? 0 : employeeId,
                employeeNo,
                name,
                optionalText(phoneField),
                optionalText(emailField),
                hireDate,
                contractStart,
                contractEnd,
                department.id(),
                position.id(),
                employment.id()
        );
    }

    /** 콤보박스를 채우고, 수정하는 직원의 기존 선택값을 ID로 찾는다. */
    private static void setOptions(
            JComboBox<ReferenceOptionDTO> box,
            List<ReferenceOptionDTO> options,
            int selectedId
    ) {
        DefaultComboBoxModel<ReferenceOptionDTO> model = new DefaultComboBoxModel<>();
        ReferenceOptionDTO selected = null;

        for (ReferenceOptionDTO option : options) {
            model.addElement(option);
            if (option.id() == selectedId) {
                selected = option;
            }
        }

        model.setSelectedItem(selected);
        box.setModel(model);
    }

    /** 입력값이 비어 있으면 null을 반환한다. */
    private static String optionalText(JTextField field) {
        String value = field.getText().strip();
        return value.isEmpty() ? null : value;
    }

    private static LocalDate readDate(JTextField field) {
        String value = optionalText(field);
        return value == null ? null : LocalDate.parse(value);
    }

    private static void addField(JPanel panel, String label, JComponent field) {
        JLabel fieldLabel = new JLabel(label);
        fieldLabel.setLabelFor(field);
        panel.add(fieldLabel);
        panel.add(field);
    }

    /** 직원 상세 정보와 콤보박스 선택지를 함께 전달한다. */
    private record FormData(
            EmployeeFormDTO employee,
            List<ReferenceOptionDTO> departments,
            List<ReferenceOptionDTO> positions,
            List<ReferenceOptionDTO> employmentTypes
    ) {}

    @FunctionalInterface
    private interface SaveTask {
        boolean run() throws SQLException;
    }
}