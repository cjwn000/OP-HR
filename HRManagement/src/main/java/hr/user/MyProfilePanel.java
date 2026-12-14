package hr.user;

import hr.common.*;
import hr.dao.ScreenDAO;
import javax.swing.*;
import java.awt.*;

public class MyProfilePanel extends ScreenPanel {

    private final JPanel fields = new JPanel(new GridLayout(0, 2, 12, 12));

    public MyProfilePanel() {
        super("내 인사정보");

        body.add(fields, BorderLayout.NORTH);
        body.add(
                new JLabel("정보 변경은 인사 담당자에게 요청해 주세요."),
                BorderLayout.SOUTH
        );
    }

    public void refresh() throws Exception {
        fields.removeAll();

        var rows = ScreenDAO.query(
                "SELECT e.employee_no,e.name,e.phone,e.email,"
                        + "d.dept_name,p.position_name,t.type_name,"
                        + "e.hire_date,e.status,e.contract_start,e.contract_end,a.username "
                        + "FROM employees e "
                        + "JOIN departments d ON e.dept_id=d.dept_id "
                        + "JOIN positions p ON e.position_id=p.position_id "
                        + "JOIN employment_types t ON e.employment_type_id=t.employment_type_id "
                        + "JOIN accounts a ON a.employee_id=e.employee_id "
                        + "WHERE e.employee_id=?",
                Session.employeeId
        );

        String[] names = {
                "사번",
                "이름",
                "전화번호",
                "이메일",
                "부서",
                "직급",
                "고용형태",
                "입사일",
                "재직상태",
                "계약 시작일",
                "계약 종료일",
                "로그인 아이디"
        };

        if (rows.isEmpty())
            message.setText("직원 정보를 찾을 수 없습니다.");

        else
            for (int i = 0; i < names.length; i++) {
                fields.add(new JLabel(names[i]));
                fields.add(new JLabel(text(rows.get(0)[i])));
            }

        fields.revalidate();
        fields.repaint();
    }
}