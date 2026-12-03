package hr.admin;

import hr.dao.AllowanceTypeDAO;
import hr.dto.AllowanceTypeDTO;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

public class AllowanceTypePanel extends JPanel {

    private final AllowanceTypeDAO dao = new AllowanceTypeDAO();
    private List<AllowanceTypeDTO> items = List.of();
    private boolean busy;

    private final DefaultTableModel model = new DefaultTableModel(
            new String[]{"항목명", "계산 방식", "기본 금액", "배율",
                    "과세 여부", "설명", "상태"}, 0
    ) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }

        @Override
        public Class<?> getColumnClass(int column) {
            return column == 2 || column == 3 ? BigDecimal.class : String.class;
        }
    };

    private final JTable table = new JTable(model);
    private final JLabel statusLabel = new JLabel(" ");
    private final JButton refreshButton = new JButton("새로고침");
    private final JButton addButton = new JButton("신규 등록");
    private final JButton editButton = new JButton("수정");
    private final JButton activeButton = new JButton("상태 변경");

    public AllowanceTypePanel() {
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

        refreshButton.addActionListener(event -> loadItems());
        addButton.addActionListener(event -> showForm(null));
        editButton.addActionListener(event -> {
            AllowanceTypeDTO item = selectedItem();
            if (item != null) {
                showForm(item);
            }
        });
        activeButton.addActionListener(event -> changeActiveStatus());
        table.getSelectionModel().addListSelectionListener(event -> updateButtons());

        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                int row = table.rowAtPoint(event.getPoint());

                if (!busy && row >= 0 && event.getClickCount() == 2
                        && SwingUtilities.isLeftMouseButton(event)) {
                    showForm(items.get(table.convertRowIndexToModel(row)));
                }
            }
        });

        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent event) {
                loadItems();
            }
        });

        updateButtons();
    }

    public void loadItems() {
        runTask("항목을 불러오는 중...", dao::findAll, this::showItems);
    }

    private void showItems(List<AllowanceTypeDTO> refreshed) {
        table.clearSelection();
        model.setRowCount(0);
        items = refreshed;

        for (AllowanceTypeDTO item : items) {
            model.addRow(new Object[]{
                    item.name(), item.calculationType(), item.defaultAmount(),
                    item.multiplier(), item.taxable() ? "과세" : "비과세",
                    item.description(), item.active() ? "활성" : "비활성"
            });
        }

        statusLabel.setText("전체 " + items.size() + "개 항목");
    }

    private void showForm(AllowanceTypeDTO current) {
        boolean registering = current == null;

        JTextField nameField = new JTextField(
                registering ? "" : current.name(), 20);
        JComboBox<String> calculationBox = new JComboBox<>(
                new String[]{"FIXED", "HOURLY_MULTIPLIER", "PERCENT"});
        JTextField amountField = new JTextField(
                registering ? "" : decimalText(current.defaultAmount()), 20);
        JTextField multiplierField = new JTextField(
                registering ? "" : decimalText(current.multiplier()), 20);
        JCheckBox taxableBox = new JCheckBox("과세", !registering && current.taxable());
        JTextField descriptionField = new JTextField(
                registering ? "" : current.description(), 20);

        if (!registering) {
            // 팀 DB에 추가 계산 방식이 있으면 수정할 때 기존 값을 표시합니다.
            DefaultComboBoxModel<String> options =
                    (DefaultComboBoxModel<String>) calculationBox.getModel();
            if (current.calculationType() != null
                    && options.getIndexOf(current.calculationType()) < 0) {
                calculationBox.addItem(current.calculationType());
            }
            calculationBox.setSelectedItem(current.calculationType());
        }

        JPanel form = new JPanel(new GridLayout(0, 2, 8, 8));
        addField(form, "항목명", nameField);
        addField(form, "계산 방식", calculationBox);
        addField(form, "기본 금액", amountField);
        addField(form, "배율·비율", multiplierField);
        addField(form, "과세 여부", taxableBox);
        addField(form, "설명", descriptionField);

        while (JOptionPane.showConfirmDialog(
                this, form, registering ? "항목 등록" : "항목 수정",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE
        ) == JOptionPane.OK_OPTION) {
            try {
                String name = nameField.getText().strip();
                if (name.isEmpty() || name.codePointCount(0, name.length()) > 50) {
                    throw new IllegalArgumentException("항목명을 1~50자로 입력하세요.");
                }

                String calculation = (String) calculationBox.getSelectedItem();
                if (calculation == null) {
                    throw new IllegalArgumentException("계산 방식을 선택하세요.");
                }

                BigDecimal amount = readDecimal(amountField, "기본 금액");
                BigDecimal multiplier = readDecimal(multiplierField, "배율·비율");

                if ("FIXED".equals(calculation) && amount == null) {
                    throw new IllegalArgumentException("정액 방식은 기본 금액을 입력하세요.");
                }
                if (("HOURLY_MULTIPLIER".equals(calculation)
                        || "PERCENT".equals(calculation)) && multiplier == null) {
                    throw new IllegalArgumentException("선택한 계산 방식의 배율·비율을 입력하세요.");
                }

                String description = descriptionField.getText().strip();
                AllowanceTypeDTO item = new AllowanceTypeDTO(
                        registering ? 0 : current.id(),
                        name, calculation, amount, multiplier,
                        taxableBox.isSelected(),
                        description.isEmpty() ? null : description,
                        registering || current.active()
                );

                runTask("항목을 저장하는 중...", () -> {
                    dao.save(item);
                    return dao.findAll();
                }, this::showItems);
                return;
            } catch (IllegalArgumentException exception) {
                JOptionPane.showMessageDialog(this, exception.getMessage());
            }
        }
    }

    private void changeActiveStatus() {
        AllowanceTypeDTO item = selectedItem();
        if (item == null) {
            return;
        }

        if (item.active()) {
            runTask("사용 여부를 확인하는 중...",
                    () -> dao.findUsage(item.id()),
                    usage -> {
                        String message = "'" + item.name() + "' 항목을 비활성화할까요?\n"
                                + "직원별 수당 참조: " + (usage.employeeAllowance() ? "있음" : "없음")
                                + "\n급여 상세 참조: " + (usage.payrollDetail() ? "있음" : "없음")
                                + "\n기존 참조 기록은 보존됩니다.";
                        confirmStatusChange(item, false, message);
                    });
        } else {
            confirmStatusChange(item, true,
                    "'" + item.name() + "' 항목을 재활성화할까요?");
        }
    }

    private void confirmStatusChange(
            AllowanceTypeDTO item, boolean active, String message
    ) {
        int choice = JOptionPane.showConfirmDialog(
                this, message, "항목 상태 변경",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE
        );

        if (choice == JOptionPane.YES_OPTION) {
            runTask("항목 상태를 변경하는 중...", () -> {
                dao.setActive(item.id(), active);
                return dao.findAll();
            }, this::showItems);
        } else {
            statusLabel.setText("전체 " + items.size() + "개 항목");
        }
    }

    private AllowanceTypeDTO selectedItem() {
        int row = table.getSelectedRow();
        return row < 0 ? null : items.get(table.convertRowIndexToModel(row));
    }

    private void updateButtons() {
        AllowanceTypeDTO item = selectedItem();

        refreshButton.setEnabled(!busy);
        addButton.setEnabled(!busy);
        editButton.setEnabled(!busy && item != null);
        activeButton.setEnabled(!busy && item != null);
        activeButton.setText(item == null ? "상태 변경"
                : item.active() ? "비활성화" : "재활성화");
    }

    private <T> void runTask(String message, DatabaseTask<T> task, Consumer<T> onSuccess) {
        if (busy) {
            return;
        }

        busy = true;
        statusLabel.setText(message);
        updateButtons();

        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws SQLException {
                return task.run();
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
                    String detail = exception.getCause() instanceof SQLException sql
                            && sql.getErrorCode() == 1062
                            ? "이미 등록된 항목명입니다."
                            : "DB 작업 결과를 확인하지 못했습니다. 새로고침해 주세요.";
                    statusLabel.setText(detail);
                    JOptionPane.showMessageDialog(
                            AllowanceTypePanel.this, detail, "수당·공제 항목 관리",
                            JOptionPane.ERROR_MESSAGE);
                    return;
                } finally {
                    busy = false;
                    updateButtons();
                }

                onSuccess.accept(result);
                updateButtons();
            }
        }.execute();
    }

    private static String decimalText(BigDecimal value) {
        return value == null ? "" : value.toPlainString();
    }

    private static BigDecimal readDecimal(JTextField field, String label) {
        String text = field.getText().strip();
        if (text.isEmpty()) {
            return null;
        }

        if (!text.matches("[0-9]+(\\.[0-9]+)?")) {
            throw new IllegalArgumentException(label + "은 0 이상의 숫자로 입력하세요.");
        }

        return new BigDecimal(text);
    }

    private static void addField(JPanel form, String text, JComponent field) {
        JLabel label = new JLabel(text);
        label.setLabelFor(field);
        form.add(label);
        form.add(field);
    }

    @FunctionalInterface
    private interface DatabaseTask<T> {
        T run() throws SQLException;
    }

}