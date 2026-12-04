package hr.admin;

import hr.dto.EmployeeListDTO;
import hr.dao.EmployeeListDAO;

import javax.swing.*;
import javax.swing.event.*;
import javax.swing.table.*;

import java.awt.*;
import java.awt.event.*;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;

/**
 * ADM-02 직원 목록·검색 화면.
 *
 * 상단 검색창과 필터 / 중앙 직원 목록 표 / 하단 작업 버튼과 상태 표시줄.
 * AdminMainFrame의 메뉴에서 열리며, EmployeeListDAO로 직원 목록을 조회한다.
 * 사번·이름 입력과 필터 선택은 현재 표에 즉시 반영한다.
 * 신규 등록 버튼, 수정 버튼, 행 더블클릭으로 ADM-03 모달을 열고
 * 저장에 성공하면 직원 목록을 다시 조회한다.
 */

public class EmployeeListPanel extends JPanel {

    private static final String ALL = "전체";
    private static final String[] COLUMN_NAMES = {
            "사번", "이름", "부서", "직급", "고용형태",
            "연락처", "입사일", "계약 종료일", "상태"
    };

    private final JTextField searchField = new JTextField(14);
    private final JComboBox<String> departmentFilter = new JComboBox<>();
    private final JComboBox<String> positionFilter = new JComboBox<>();
    private final JComboBox<String> employmentFilter = new JComboBox<>();
    private final JComboBox<String> statusFilter = new JComboBox<>();

    private final EmployeeTableModel tableModel = new EmployeeTableModel();
    private final JTable table = new JTable(tableModel);
    private final TableRowSorter<EmployeeTableModel> sorter =
            new TableRowSorter<>(tableModel);

    private final JLabel countLabel = new JLabel();
    private final JButton refreshButton = new JButton("새로고침");
    private final JButton editButton = new JButton("선택 직원 수정");

    private final EmployeeListDAO employeeListDAO = new EmployeeListDAO();
    private final EmployeeService employeeService = new EmployeeService();
    private final JButton resignButton = new JButton("퇴사 처리");
    private final JButton addButton = new JButton("신규 등록");
    private boolean loading;
    private boolean resigning;

    // null은 신규 등록, 직원 ID는 해당 직원의 수정 요청을 뜻합니다.
    public EmployeeListPanel() {

        setLayout(new BorderLayout(0, 10));
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        setFilterOptions(departmentFilter, List.of());
        setFilterOptions(positionFilter, List.of());
        setFilterOptions(employmentFilter, List.of());
        setFilterOptions(statusFilter, List.of());



        JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEFT));
        filters.add(new JLabel("사번·이름"));
        filters.add(searchField);
        filters.add(new JLabel("부서"));
        filters.add(departmentFilter);
        filters.add(new JLabel("직급"));
        filters.add(positionFilter);
        filters.add(new JLabel("고용형태"));
        filters.add(employmentFilter);
        filters.add(new JLabel("상태"));
        filters.add(statusFilter);
        add(filters, BorderLayout.NORTH);

        table.setRowSorter(sorter);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFillsViewportHeight(true);
        table.setRowHeight(25);
        add(new JScrollPane(table), BorderLayout.CENTER);

        addButton.addActionListener(event -> openFormAndReload(null));

        editButton.setEnabled(false);
        editButton.addActionListener(event -> editSelectedEmployee());
        refreshButton.addActionListener(event -> reloadEmployees());

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(refreshButton);
        buttons.add(addButton);
        buttons.add(editButton);
        buttons.add(resignButton);
        resignButton.addActionListener(event -> resignSelectedEmployee());

        JPanel footer = new JPanel(new BorderLayout());
        footer.add(countLabel, BorderLayout.WEST);
        footer.add(buttons, BorderLayout.EAST);
        add(footer, BorderLayout.SOUTH);

        departmentFilter.addActionListener(event -> applyFilters());
        positionFilter.addActionListener(event -> applyFilters());
        employmentFilter.addActionListener(event -> applyFilters());
        statusFilter.addActionListener(event -> applyFilters());

        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent event) {
                applyFilters();
            }

            @Override
            public void removeUpdate(DocumentEvent event) {
                applyFilters();
            }

            @Override
            public void changedUpdate(DocumentEvent event) {
                applyFilters();
            }
        });

        table.getSelectionModel().addListSelectionListener(event ->
                updateActionButtons());

        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (SwingUtilities.isLeftMouseButton(event)
                        && event.getClickCount() == 2
                        && table.rowAtPoint(event.getPoint()) >= 0) {
                    editSelectedEmployee();
                }
            }
        });

        applyFilters();
        updateActionButtons();

        // 화면이 표시될 때 목록을 자동으로 불러온다.
        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0
                    && isShowing()) {
                reloadEmployees();
            }
        });
    }

    /** ADM-02를 열거나 새로고침할 때 직원 목록과 필터 항목을 비동기로 조회한다. */
    public void reloadEmployees() {
        if (loading || resigning) {
            return;
        }

        loading = true;
        updateActionButtons();
        countLabel.setText("직원 목록을 불러오는 중...");

        new SwingWorker<EmployeeListData, Void>() {
            @Override
            protected EmployeeListData doInBackground() throws Exception {
                return new EmployeeListData(
                        employeeListDAO.findAllForList(),
                        employeeListDAO.findActiveDepartmentNames(),
                        employeeListDAO.findActivePositionNames(),
                        employeeListDAO.findActiveEmploymentTypeNames()
                );
            }

            @Override
            protected void done() {
                try {
                    EmployeeListData data = get();

                    setFilterOptions(departmentFilter, data.departments());
                    setFilterOptions(positionFilter, data.positions());
                    setFilterOptions(employmentFilter, data.employmentTypes());
                    List<String> statuses = data.employees().stream()
                            .map(EmployeeListDTO::status)
                            .filter(status -> status != null && !status.isBlank())
                            .map(EmployeeListPanel::statusLabel)
                            .distinct()
                            .sorted()
                            .toList();

                    setFilterOptions(statusFilter, statuses);

                    tableModel.setEmployees(data.employees());
                    loading = false;
                    applyFilters();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    countLabel.setText("직원 목록 조회가 중단됐습니다.");
                } catch (ExecutionException exception) {
                    countLabel.setText("직원 목록 조회에 실패했습니다.");
                    JOptionPane.showMessageDialog(
                            EmployeeListPanel.this,
                            "직원 목록을 불러오지 못했습니다. DB 연결과 테이블 구조를 확인하세요.",
                            "DB 조회 오류",
                            JOptionPane.ERROR_MESSAGE
                    );
                } finally {
                    loading = false;
                    updateActionButtons();
                }
            }
        }.execute();
    }

    private void setFilterOptions(JComboBox<String> comboBox, List<String> values) {
        Object previousSelection = comboBox.getSelectedItem();

        DefaultComboBoxModel<String> options = new DefaultComboBoxModel<>();
        options.addElement(ALL);
        values.forEach(options::addElement);
        comboBox.setModel(options);

        if (options.getIndexOf(previousSelection) >= 0) {
            comboBox.setSelectedItem(previousSelection);
        }
    }
    /** 검색어와 네 가지 필터 조건을 현재 표에 적용하고 표시 인원수를 갱신한다. */
    private void applyFilters() {
        String keyword = searchField.getText().strip().toLowerCase(Locale.ROOT);
        Object department = departmentFilter.getSelectedItem();
        Object position = positionFilter.getSelectedItem();
        Object employmentType = employmentFilter.getSelectedItem();
        Object status = statusFilter.getSelectedItem();

        sorter.setRowFilter(new RowFilter<EmployeeTableModel, Integer>() {
            @Override
            public boolean include(
                    Entry<? extends EmployeeTableModel, ? extends Integer> entry
            ) {
                EmployeeListDTO employee = tableModel.getEmployee(entry.getIdentifier());
                boolean matchesKeyword = keyword.isEmpty()
                        || containsKeyword(employee.employeeNo(), keyword)
                        || containsKeyword(employee.name(), keyword);

                return matchesKeyword
                        && matchesSelection(department, employee.department())
                        && matchesSelection(position, employee.position())
                        && matchesSelection(employmentType, employee.employmentType())
                        && matchesSelection(status, statusLabel(employee.status()));
            }
        });

        if (!loading && !resigning) {
            countLabel.setText("표시 " + table.getRowCount()
                    + "명 / 전체 " + tableModel.getRowCount() + "명");
        }
    }

    private static boolean containsKeyword(String value, String keyword) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(keyword);
    }

    private static boolean matchesSelection(Object selection, String value) {
        return selection == null || ALL.equals(selection) || selection.equals(value);
    }

    private static String statusLabel(String status) {
        if (status == null) {
            return "";
        }

        return switch (status) {
            case "ACTIVE" -> "재직";
            case "ON_LEAVE" -> "휴직";
            case "RESIGNED" -> "퇴사";
            default -> status;
        };
    }

    /** 정렬·필터가 적용된 표에서 선택 행을 원본 행으로 변환해 직원 ID를 찾는다. */
    private void editSelectedEmployee() {
        int viewRow = table.getSelectedRow();
        if (viewRow < 0) {
            return;
        }

        int modelRow = table.convertRowIndexToModel(viewRow);
        int employeeId = tableModel.getEmployee(modelRow).employeeId();
        openFormAndReload(employeeId);
    }
    /** 직원 ID가 null이면 등록, ID가 있으면 수정 창을 열고 저장 성공 시 목록을 갱신한다. */
    private EmployeeListDTO selectedEmployee() {
        int row = table.getSelectedRow();
        return row < 0 ? null : tableModel.getEmployee(table.convertRowIndexToModel(row));
    }

    private void updateActionButtons() {
        EmployeeListDTO employee = selectedEmployee();
        boolean available = !loading && !resigning;
        refreshButton.setEnabled(available);
        addButton.setEnabled(available);
        editButton.setEnabled(available && employee != null);
        resignButton.setEnabled(available && employee != null
                && ("ACTIVE".equals(employee.status()) || "ON_LEAVE".equals(employee.status())));
    }

    /** 선택한 직원의 퇴사를 확인하고, 서비스 처리 결과를 목록에 반영한다. */
    private void resignSelectedEmployee() {
        if (!resignButton.isEnabled()) {
            return;
        }

        EmployeeListDTO employee = selectedEmployee();
        int choice = JOptionPane.showConfirmDialog(
                this,
                employee.name() + " (" + employee.employeeNo() + ") 직원을 퇴사 처리할까요?\n"
                        + "계정이 비활성화되고 대기 중인 휴가 신청이 취소됩니다.",
                "퇴사 처리 확인", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE
        );
        if (choice != JOptionPane.YES_OPTION) {
            return;
        }

        resigning = true;
        updateActionButtons();
        countLabel.setText("퇴사 처리 중...");

        new SwingWorker<Boolean, Void>() {
            @Override
            protected Boolean doInBackground() throws java.sql.SQLException {
                return employeeService.resign(employee.employeeId());
            }

            @Override
            protected void done() {
                try {
                    if (!get()) {
                        JOptionPane.showMessageDialog(
                                EmployeeListPanel.this, "이미 처리됐거나 퇴사 처리할 수 없는 직원입니다."
                        );
                    }
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    JOptionPane.showMessageDialog(
                            EmployeeListPanel.this, "퇴사 처리 결과 확인이 중단됐습니다."
                    );
                } catch (ExecutionException exception) {
                    JOptionPane.showMessageDialog(
                            EmployeeListPanel.this, "퇴사 처리 중 오류가 발생했습니다.",
                            "퇴사 처리 오류", JOptionPane.ERROR_MESSAGE
                    );
                } finally {
                    resigning = false;
                    reloadEmployees();
                }
            }
        }.execute();
    }

    private void openFormAndReload(Integer employeeId) {
        if (loading || resigning) {
            return;
        }

        EmployeeFormDialog dialog = new EmployeeFormDialog(
                SwingUtilities.getWindowAncestor(this),
                employeeId
        );
        dialog.setVisible(true);

        if (dialog.isSaved()) {
            reloadEmployees();
        }
    }

    private record EmployeeListData(
            List<EmployeeListDTO> employees,
            List<String> departments,
            List<String> positions,
            List<String> employmentTypes
    ) {}

    private static final class EmployeeTableModel extends DefaultTableModel {
        private List<EmployeeListDTO> employees = List.of();

        EmployeeTableModel() {
            super(COLUMN_NAMES, 0);
        }

        void setEmployees(List<EmployeeListDTO> employees) {
            List<EmployeeListDTO> newEmployees = List.copyOf(employees);

            setRowCount(0);
            this.employees = newEmployees;

            for (EmployeeListDTO employee : newEmployees) {
                addRow(new Object[]{
                        employee.employeeNo(),
                        employee.name(),
                        employee.department(),
                        employee.position(),
                        employee.employmentType(),
                        employee.phone(),
                        employee.hireDate(),
                        employee.contractEnd(),
                        statusLabel(employee.status())
                });
            }
        }

        EmployeeListDTO getEmployee(int modelRow) {
            return employees.get(modelRow);
        }

        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }

        @Override
        public Class<?> getColumnClass(int column) {
            return switch (column) {
                case 6, 7 -> LocalDate.class;
                default -> String.class;
            };
        }
    }

    // IntelliJ에서 이 main()을 실행하면 직원 목록 화면만 열립니다.

}
