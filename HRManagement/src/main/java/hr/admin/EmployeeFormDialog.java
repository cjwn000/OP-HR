package hr.admin;

import hr.dao.EmployeeDAO;
import hr.dao.EmployeeDAO.ReferenceOption;
import hr.dto.EmployeeDTO;
import hr.common.HashUtil;

import javax.swing.*;
import java.awt.*;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.Objects;
import java.util.Arrays;

public class EmployeeFormDialog extends JDialog {

    private final EmployeeDAO employeeDAO = new EmployeeDAO();

    private final JTextField employeeNoField = new JTextField(18);
    private final JTextField nameField = new JTextField(18);
    private final JTextField phoneField = new JTextField(18);
    private final JTextField emailField = new JTextField(18);
    private final JTextField hireDateField = new JTextField(18);
    private final JTextField contractStartField = new JTextField(18);
    private final JTextField contractEndField = new JTextField(18);

    private final JComboBox<ReferenceOption> departmentBox = new JComboBox<>();
    private final JComboBox<ReferenceOption> positionBox = new JComboBox<>();
    private final JComboBox<ReferenceOption> employmentTypeBox = new JComboBox<>();

    private final JButton saveButton = new JButton("저장");
    private final JButton cancelButton = new JButton("닫기");
    private final JLabel statusLabel = new JLabel("직원 정보를 불러오는 중...");
    private final EmployeeService employeeService = new EmployeeService();
    private final JTextField baseSalaryField = new JTextField(18);
    private final JTextField usernameField = new JTextField(18);
    private final JPasswordField passwordField = new JPasswordField(18);
    private boolean saved;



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
        saveButton.addActionListener(event -> {
            if (registering) {
                registerEmployee();
            } else {
                saveEmployee(employeeId);
            }
        });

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
        saveButton.addActionListener(event -> saveEmployee(employeeId));
        getRootPane().setDefaultButton(saveButton);

        pack();
        setLocationRelativeTo(owner);

        if (registering) {
            loadRegistrationOptions();
        } else {
            loadEmployee(employeeId);
        }
    }


    public boolean isSaved() {
        return saved;
    }

    private void loadEmployee(int employeeId) {
        new SwingWorker<FormData, Void>() {
            @Override
            protected FormData doInBackground() throws SQLException {
                EmployeeDTO employee = employeeDAO.findById(employeeId);

                if (employee == null || "RESIGNED".equals(employee.getStatus())) {
                    return null;
                }

                return new FormData(
                        employee,
                        employeeDAO.findDepartmentOptions(employee.getDeptId()),
                        employeeDAO.findPositionOptions(employee.getPositionId()),
                        employeeDAO.findEmploymentTypeOptions(employee.getEmploymentTypeId())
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
                    statusLabel.setText("날짜 형식: YYYY-MM-DD");
                    saveButton.setEnabled(true);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    statusLabel.setText("직원 정보 조회가 중단됐습니다.");
                } catch (ExecutionException exception) {
                    statusLabel.setText("직원 정보를 불러오지 못했습니다.");
                }
            }
        }.execute();
    }

    private void fillForm(FormData data) {
        EmployeeDTO employee = data.employee();

        employeeNoField.setText(employee.getEmployeeNo());
        nameField.setText(employee.getName());
        phoneField.setText(employee.getPhone());
        emailField.setText(employee.getEmail());
        hireDateField.setText(Objects.toString(employee.getHireDate(), ""));
        contractStartField.setText(Objects.toString(employee.getContractStart(), ""));
        contractEndField.setText(Objects.toString(employee.getContractEnd(), ""));

        selectOption(departmentBox, data.departments(), employee.getDeptId());
        selectOption(positionBox, data.positions(), employee.getPositionId());
        selectOption(employmentTypeBox, data.employmentTypes(),
                employee.getEmploymentTypeId());
    }

    private void saveEmployee(int employeeId) {
        EmployeeDTO employee;
        try {
            employee = readForm(employeeId);
        } catch (DateTimeParseException exception) {
            statusLabel.setText("날짜를 YYYY-MM-DD 형식으로 입력하세요.");
            return;
        } catch (IllegalArgumentException exception) {
            statusLabel.setText(exception.getMessage());
            return;
        }

        saveButton.setEnabled(false);
        cancelButton.setEnabled(false);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        statusLabel.setText("저장 중...");

        new SwingWorker<Boolean, Void>() {
            @Override
            protected Boolean doInBackground() throws SQLException {
                return employeeDAO.updateEmployee(employee);
            }

            @Override
            protected void done() {
                try {
                    saved = get();
                    if (saved) {
                        dispose();
                        return;
                    }
                    statusLabel.setText("변경된 행이 없습니다. 목록을 확인하세요.");
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    statusLabel.setText("저장 결과 확인이 중단됐습니다.");
                } catch (ExecutionException exception) {
                    statusLabel.setText("저장에 실패했습니다. DB 연결과 입력값을 확인하세요.");
                } finally {
                    saveButton.setEnabled(true);
                    cancelButton.setEnabled(true);
                    setDefaultCloseOperation(DISPOSE_ON_CLOSE);
                }
            }
        }.execute();
    }
    private void loadRegistrationOptions() {
        statusLabel.setText("부서·직급·고용형태를 불러오는 중...");

        new SwingWorker<FormData, Void>() {
            @Override
            protected FormData doInBackground() throws SQLException {
                // 기존 직원의 선택값을 포함할 필요가 없어 0을 전달합니다.
                return new FormData(
                        null,
                        employeeDAO.findDepartmentOptions(0),
                        employeeDAO.findPositionOptions(0),
                        employeeDAO.findEmploymentTypeOptions(0)
                );
            }

            @Override
            protected void done() {
                if (!isDisplayable()) {
                    return;
                }

                try {
                    FormData data = get();
                    selectOption(departmentBox, data.departments(), 0);
                    selectOption(positionBox, data.positions(), 0);
                    selectOption(employmentTypeBox, data.employmentTypes(), 0);

                    if (data.departments().isEmpty() || data.positions().isEmpty()
                            || data.employmentTypes().isEmpty()) {
                        statusLabel.setText("활성 부서·직급·고용형태를 먼저 등록하세요.");
                        return;
                    }

                    statusLabel.setText("날짜를 YYYY-MM-DD 형식으로 입력하세요.");
                    saveButton.setEnabled(true);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    statusLabel.setText("기준정보 조회가 중단됐습니다.");
                } catch (ExecutionException exception) {
                    statusLabel.setText("기준정보를 불러오지 못했습니다.");
                }
            }
        }.execute();
    }

    private void registerEmployee() {
        String employeeNo = employeeNoField.getText().strip();
        String username = usernameField.getText().strip();

        if (employeeNo.isEmpty() || username.isEmpty()) {
            statusLabel.setText("사번과 로그인 아이디를 입력하세요.");
            return;
        }

        EmployeeDTO employee;
        BigDecimal baseSalary;

        try {
            // INSERT에서 ID가 생성되므로 여기서 전달한 0은 폼 검증용입니다.
            employee = readForm(0);
            employee.setEmployeeNo(employeeNo);

            baseSalary = new BigDecimal(baseSalaryField.getText().strip());
            if (baseSalary.signum() < 0 || baseSalary.scale() > 2) {
                statusLabel.setText("기본급은 0 이상, 소수점 둘째 자리까지 입력하세요.");
                return;
            }
        } catch (DateTimeParseException exception) {
            statusLabel.setText("날짜를 YYYY-MM-DD 형식으로 입력하세요.");
            return;
        } catch (NumberFormatException exception) {
            statusLabel.setText("기본급을 숫자로 입력하세요.");
            return;
        } catch (IllegalArgumentException exception) {
            statusLabel.setText(exception.getMessage());
            return;
        }

        char[] password = passwordField.getPassword();
        if (password.length == 0) {
            statusLabel.setText("초기 비밀번호를 입력하세요.");
            return;
        }

        saveButton.setEnabled(false);
        cancelButton.setEnabled(false);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        statusLabel.setText("직원 등록 중...");

        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws SQLException {
                try {
                    // 로그인에서 사용하는 비밀번호 해시 메서드와 맞춰 주세요.
                    String passwordHash = HashUtil.sha256(new String(password));
                    employeeService.register(employee, baseSalary, username, passwordHash);
                    return null;
                } finally {
                    Arrays.fill(password, '\0');
                }
            }

            @Override
            protected void done() {
                try {
                    get();
                    saved = true;
                    dispose();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    statusLabel.setText("등록 결과 확인이 중단됐습니다.");
                } catch (ExecutionException exception) {
                    statusLabel.setText("등록에 실패했습니다. 사번·아이디 중복과 DB 설정을 확인하세요.");
                } finally {
                    passwordField.setText("");
                    saveButton.setEnabled(true);
                    cancelButton.setEnabled(true);
                    setDefaultCloseOperation(DISPOSE_ON_CLOSE);
                }
            }
        }.execute();
    }

    private EmployeeDTO readForm(int employeeId) {
        String name = nameField.getText().strip();
        if (name.isEmpty()) {
            throw new IllegalArgumentException("이름을 입력하세요.");
        }

        LocalDate hireDate = readDate(hireDateField);
        LocalDate contractStart = readDate(contractStartField);
        LocalDate contractEnd = readDate(contractEndField);

        if (hireDate == null) {
            throw new IllegalArgumentException("입사일을 입력하세요.");
        }

        if (contractStart != null && contractEnd != null
                && contractEnd.isBefore(contractStart)) {
            throw new IllegalArgumentException("계약 종료일은 시작일 이후로 입력하세요.");
        }

        ReferenceOption department = (ReferenceOption) departmentBox.getSelectedItem();
        ReferenceOption position = (ReferenceOption) positionBox.getSelectedItem();
        ReferenceOption employmentType =
                (ReferenceOption) employmentTypeBox.getSelectedItem();

        if (department == null || position == null || employmentType == null) {
            throw new IllegalArgumentException("부서, 직급, 고용형태를 선택하세요.");
        }

        EmployeeDTO employee = new EmployeeDTO();
        employee.setEmployeeId(employeeId);
        employee.setName(name);
        employee.setPhone(optionalText(phoneField));
        employee.setEmail(optionalText(emailField));
        employee.setHireDate(hireDate);
        employee.setContractStart(contractStart);
        employee.setContractEnd(contractEnd);
        employee.setDeptId(department.id());
        employee.setPositionId(position.id());
        employee.setEmploymentTypeId(employmentType.id());
        return employee;
    }

    private static void addField(JPanel panel, String label, JComponent field) {
        JLabel fieldLabel = new JLabel(label);
        fieldLabel.setLabelFor(field);
        panel.add(fieldLabel);
        panel.add(field);
    }

    private static void selectOption(
            JComboBox<ReferenceOption> box, List<ReferenceOption> options, int id
    ) {
        DefaultComboBoxModel<ReferenceOption> model = new DefaultComboBoxModel<>();
        ReferenceOption selected = null;

        for (ReferenceOption option : options) {
            model.addElement(option);
            if (option.id() == id) {
                selected = option;
            }
        }

        box.setModel(model);
        box.setSelectedItem(selected);
    }

    private static LocalDate readDate(JTextField field) {
        String value = optionalText(field);
        return value == null ? null : LocalDate.parse(value);
    }

    private static String optionalText(JTextField field) {
        String value = field.getText().strip();
        return value.isEmpty() ? null : value;
    }

    private record FormData(
            EmployeeDTO employee,
            List<ReferenceOption> departments,
            List<ReferenceOption> positions,
            List<ReferenceOption> employmentTypes
    ) {}
}