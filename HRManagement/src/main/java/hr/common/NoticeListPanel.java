package hr.common;

import hr.dao.ScreenDAO;
import javax.swing.*;
import java.awt.*;
import java.util.*;

public class NoticeListPanel extends ScreenPanel {

    private final boolean admin;
    private final JTextField search = new JTextField(20), title = new JTextField();
    private final JTextArea content = new JTextArea(8, 30);
    private final JCheckBox pinned = new JCheckBox("상단 고정");
    private final JTable list = table("고정", "제목", "작성자", "작성일", "수정일");

    private java.util.List<Object[]> rows = java.util.List.of();
    private Integer id;

    public NoticeListPanel(boolean admin) {
        super(admin ? "공지사항 관리" : "공지사항");
        this.admin = admin;

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(search);

        JButton find = new JButton("검색"), all = new JButton("전체 보기");

        top.add(find);
        top.add(all);

        find.addActionListener(e -> reload());

        all.addActionListener(e -> {
            search.setText("");
            reload();
        });

        body.add(top, BorderLayout.NORTH);

        JPanel editor = new JPanel(new BorderLayout(8, 8));

        editor.add(title, BorderLayout.NORTH);

        content.setLineWrap(true);
        content.setWrapStyleWord(true);

        editor.add(new JScrollPane(content));

        title.setEditable(admin);
        content.setEditable(admin);

        if (admin) {
            JPanel actions = new JPanel();

            actions.add(pinned);

            for (String action : new String[]{"새 공지", "등록", "수정", "삭제"}) {
                JButton b = new JButton(action);

                actions.add(b);
                b.addActionListener(e -> act(action));
            }

            editor.add(actions, BorderLayout.SOUTH);
        }

        JSplitPane split = new JSplitPane(
                JSplitPane.VERTICAL_SPLIT,
                new JScrollPane(list),
                editor
        );

        split.setResizeWeight(.5);
        body.add(split);

        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

        list.getSelectionModel().addListSelectionListener(e -> {
            int i = list.getSelectedRow();

            if (!e.getValueIsAdjusting() && i >= 0 && i < rows.size()) {
                Object[] r = rows.get(i);

                id = ((Number) r[0]).intValue();

                title.setText(text(r[2]));
                content.setText(text(r[6]));

                pinned.setSelected(
                        Boolean.TRUE.equals(r[1]) || "1".equals(text(r[1]))
                );
            }
        });
    }

    private void clear() {
        id = null;

        list.clearSelection();
        title.setText("");
        content.setText("");
        pinned.setSelected(false);
    }

    public void refresh() throws Exception {
        clear();

        rows = java.util.List.of();
        fill(list, rows);

        if (admin && !"ADMIN".equals(Session.role))
            throw new SecurityException();

        String k = "%" + search.getText().strip() + "%";

        rows = ScreenDAO.query(
                "SELECT n.notice_id,n.is_pinned,n.title,e.name,n.created_at,n.updated_at,n.content "
                        + "FROM notices n "
                        + "JOIN accounts a ON n.author_account_id=a.account_id "
                        + "JOIN employees e ON a.employee_id=e.employee_id "
                        + "WHERE n.title LIKE ? OR n.content LIKE ? "
                        + "ORDER BY n.is_pinned DESC,n.created_at DESC,n.notice_id DESC",
                k, k
        );

        var display = new ArrayList<Object[]>();

        for (var r : rows)
            display.add(new Object[]{r[1], r[2], r[3], r[4], r[5]});

        fill(list, display);

        if (rows.isEmpty())
            message.setText("공지사항이 없습니다.");
    }

    private void act(String action) {
        if (!admin || !"ADMIN".equals(Session.role))
            return;

        try {
            if (action.equals("새 공지")) {
                clear();
                return;
            }

            if (action.equals("삭제")) {
                if (id == null)
                    return;

                if (JOptionPane.showConfirmDialog(
                        this,
                        "선택한 공지사항을 삭제하시겠습니까?",
                        "삭제",
                        JOptionPane.YES_NO_OPTION
                ) != JOptionPane.YES_OPTION)
                    return;

                ScreenDAO.update(
                        "DELETE FROM notices WHERE notice_id=?",
                        id
                );

            } else {
                String t = title.getText().strip(),
                        c = content.getText().strip();

                if (t.isEmpty() || t.length() > 200 || c.isEmpty()) {
                    message.setText("제목(1~200자)과 본문을 입력하세요.");
                    return;
                }

                if (action.equals("등록") && id == null)
                    ScreenDAO.update(
                            "INSERT INTO notices(author_account_id,title,content,is_pinned) "
                                    + "VALUES(?,?,?,?)",
                            Session.accountId, t, c, pinned.isSelected()
                    );

                else if (action.equals("수정") && id != null)
                    ScreenDAO.update(
                            "UPDATE notices SET title=?,content=?,is_pinned=? "
                                    + "WHERE notice_id=?",
                            t, c, pinned.isSelected(), id
                    );

                else {
                    message.setText("새 공지 또는 수정할 공지를 선택하세요.");
                    return;
                }
            }

            reload();
            message.setText("처리 완료");

        } catch (Exception ex) {
            message.setText("공지 처리 실패");
            ex.printStackTrace();
        }
    }
}