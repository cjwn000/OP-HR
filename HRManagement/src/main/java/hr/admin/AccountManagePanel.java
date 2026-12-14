package hr.admin;

import hr.common.ComboItem;
import hr.common.HashUtil;
import hr.common.ScreenPanel;
import hr.common.Session;
import hr.dao.ScreenDAO;

import javax.swing.*;
import java.awt.*;
import java.sql.SQLIntegrityConstraintViolationException;
import java.util.List;

/**
 * ADM-04 계정·권한 관리.
 * 계정 발급(초기 비밀번호 = 사번), 권한(ADMIN/USER)·활성 변경, 비밀번호 초기화.
 * 계정은 삭제하지 않고 is_active 로만 관리한다(notices 가 계정을 참조).
 */
public class AccountManagePanel extends ScreenPanel {

    private final JTextField search = new JTextField(12);
    private final JComboBox<String> roleFilter = new JComboBox<>(new String[]{"전체", "ADMIN", "USER"});
    private final JComboBox<String> activeFilter = new JComboBox<>(new String[]{"전체", "활성", "비활성"});
    private final JTable list = table("계정ID", "아이디", "사번", "이름", "권한", "활성", "생성일", "직원상태");

    private final JLabel target = new JLabel("새 계정 발급");
    private final JComboBox<ComboItem> employee = new JComboBox<>();
    private final JTextField username = new JTextField(14);
    private final JComboBox<String> role = new JComboBox<>(new String[]{"USER", "ADMIN"});
    private final JCheckBox active = new JCheckBox("사용", true);
    private final JButton create = new JButton("계정 생성");
    private final JButton save = new JButton("권한/상태 저장");
    private final JButton reset = new JButton("비밀번호 초기화");

    private List<Object[]> rows = List.of();
    private Object[] selected;

    public AccountManagePanel() {
        super("계정·권한 관리");

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(new JLabel("검색(아이디/이름)"));
        top.add(search);
        top.add(new JLabel("권한"));
        top.add(roleFilter);
        top.add(new JLabel("상태"));
        top.add(activeFilter);
        JButton find = new JButton("조회");
        top.add(find);

        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createTitledBorder("계정 정보"));
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(4, 4, 4, 4);
        g.anchor = GridBagConstraints.WEST;
        g.fill = GridBagConstraints.HORIZONTAL;
        Object[][] fields = {
                {"대상", target}, {"직원(계정 없음)", employee}, {"아이디", username},
                {"권한", role}, {"활성", active}};
        for (int i = 0; i < fields.length; i++) {
            g.gridy = i;
            g.gridx = 0;
            form.add(new JLabel((String) fields[i][0]), g);
            g.gridx = 1;
            form.add((Component) fields[i][1], g);
        }

        JButton clear = new JButton("신규");
        JPanel buttons = new JPanel(new GridLayout(0, 2, 4, 4));
        buttons.add(clear);
        buttons.add(create);
        buttons.add(save);
        buttons.add(reset);
        g.gridy = fields.length;
        g.gridx = 0;
        g.gridwidth = 2;
        form.add(buttons, g);
        g.gridy++;
        form.add(new JLabel("<html>초기 비밀번호 = 사번<br>본인 계정은 권한·상태 변경 불가</html>"), g);

        JPanel right = new JPanel(new BorderLayout());
        right.add(form, BorderLayout.NORTH);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, new JScrollPane(list), right);
        split.setResizeWeight(1);

        body.add(top, BorderLayout.NORTH);
        body.add(split);

        find.addActionListener(e -> act(this::search));
        search.addActionListener(e -> act(this::search));
        clear.addActionListener(e -> act(this::refresh));
        create.addActionListener(e -> act(this::createAccount));
        save.addActionListener(e -> act(this::saveAccount));
        reset.addActionListener(e -> act(this::resetPassword));

        list.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && list.getSelectedRow() >= 0) select(rows.get(list.getSelectedRow()));
        });
    }

    @Override
    public void refresh() throws Exception {
        search();

        // 아직 계정이 없는 재직/휴직 직원만
        ComboItem.fill(employee, null, ScreenDAO.query(
                "SELECT e.employee_id, CONCAT(e.employee_no,' ',e.name) FROM employees e "
                        + "LEFT JOIN accounts a ON a.employee_id=e.employee_id "
                        + "WHERE a.account_id IS NULL AND e.status<>'RESIGNED' ORDER BY e.employee_no"));

        selected = null;
        target.setText("새 계정 발급");
        employee.setEnabled(true);
        username.setText("");
        username.setEditable(true);
        role.setSelectedItem("USER");
        active.setSelected(true);
        create.setEnabled(true);
        save.setEnabled(false);
        reset.setEnabled(false);
    }

    private void search() throws Exception {
        String like = "%" + search.getText().trim() + "%";
        String r = roleFilter.getSelectedIndex() == 0 ? "" : (String) roleFilter.getSelectedItem();
        int a = activeFilter.getSelectedIndex() == 0 ? -1 : activeFilter.getSelectedIndex() == 1 ? 1 : 0;

        rows = ScreenDAO.query(
                "SELECT a.account_id, a.username, e.employee_no, e.name, a.role, IF(a.is_active,'Y','N'), "
                        + "DATE_FORMAT(a.created_at,'%Y-%m-%d'), e.status "
                        + "FROM accounts a JOIN employees e ON a.employee_id=e.employee_id "
                        + "WHERE (a.username LIKE ? OR e.name LIKE ?) AND (?='' OR a.role=?) "
                        + "AND (?<0 OR a.is_active=?) ORDER BY a.account_id",
                like, like, r, r, a, a);
        fill(list, rows);

        if (rows.isEmpty()) message.setText("조건에 맞는 계정이 없습니다.");
    }

    private void select(Object[] row) {
        selected = row;
        target.setText(row[2] + " " + row[3]);
        employee.setEnabled(false);
        username.setText((String) row[1]);
        username.setEditable(false);
        role.setSelectedItem(row[4]);
        active.setSelected("Y".equals(row[5]));
        create.setEnabled(false);

        boolean self = ((Number) row[0]).intValue() == Session.accountId;
        save.setEnabled(!self);
        reset.setEnabled(true);
        message.setText(self ? "본인 계정의 권한·상태는 변경할 수 없습니다." : " ");
    }

    private void createAccount() throws Exception {
        if (!(employee.getSelectedItem() instanceof ComboItem emp))
            throw new IllegalArgumentException("계정이 없는 직원을 선택하세요.");

        String id = username.getText().trim();
        if (!id.matches("[A-Za-z0-9]{4,20}"))
            throw new IllegalArgumentException("아이디는 영문·숫자 4~20자로 입력하세요.");

        if (((Number) ScreenDAO.query("SELECT COUNT(*) FROM accounts WHERE username=?", id).get(0)[0]).intValue() > 0)
            throw new IllegalArgumentException("이미 사용 중인 아이디입니다.");

        String employeeNo = (String) ScreenDAO.query(
                "SELECT employee_no FROM employees WHERE employee_id=?", emp.id()).get(0)[0];

        try {
            ScreenDAO.update(
                    "INSERT INTO accounts(employee_id,username,password_hash,role,is_active) VALUES(?,?,?,?,?)",
                    emp.id(), id, HashUtil.sha256(employeeNo), role.getSelectedItem(), active.isSelected());
        } catch (SQLIntegrityConstraintViolationException e) {
            throw new IllegalArgumentException("이미 계정이 있는 직원이거나 중복된 아이디입니다.");
        }

        refresh();
        message.setText("계정을 만들었습니다. 초기 비밀번호는 사번(" + employeeNo + ")이며 첫 로그인 후 변경하도록 안내하세요.");
    }

    private void saveAccount() throws Exception {
        if (selected == null) throw new IllegalArgumentException("변경할 계정을 선택하세요.");

        int accountId = ((Number) selected[0]).intValue();
        if (accountId == Session.accountId)
            throw new IllegalArgumentException("본인 계정의 권한·상태는 변경할 수 없습니다.");

        String newRole = (String) role.getSelectedItem();
        boolean newActive = active.isSelected();

        boolean wasActiveAdmin = "ADMIN".equals(selected[4]) && "Y".equals(selected[5]);
        if (wasActiveAdmin && !("ADMIN".equals(newRole) && newActive)) {
            long admins = ((Number) ScreenDAO.query(
                    "SELECT COUNT(*) FROM accounts WHERE role='ADMIN' AND is_active=TRUE").get(0)[0]).longValue();
            if (admins <= 1) throw new IllegalArgumentException("마지막 활성 관리자는 해제할 수 없습니다.");
        }

        if (newActive && "RESIGNED".equals(selected[7]))
            throw new IllegalArgumentException("퇴사 처리된 직원의 계정은 활성화할 수 없습니다.");

        ScreenDAO.update("UPDATE accounts SET role=?, is_active=? WHERE account_id=?", newRole, newActive, accountId);

        refresh();
        message.setText("저장했습니다. 권한 변경은 해당 사용자의 다음 로그인부터 적용됩니다.");
    }

    private void resetPassword() throws Exception {
        if (selected == null) throw new IllegalArgumentException("초기화할 계정을 선택하세요.");

        String employeeNo = (String) selected[2];
        if (JOptionPane.showConfirmDialog(this,
                selected[1] + " 계정의 비밀번호를 사번(" + employeeNo + ")으로 초기화할까요?",
                "비밀번호 초기화", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;

        ScreenDAO.update("UPDATE accounts SET password_hash=? WHERE account_id=?",
                HashUtil.sha256(employeeNo), selected[0]);
        message.setText("비밀번호를 사번으로 초기화했습니다.");
    }
}
