package hr.common;

import javax.swing.*;
import java.util.List;

/**
 * 콤보박스 항목. 화면에는 이름(toString), 저장에는 id를 쓴다.
 * id 0은 "전체" 같은 선택 안 함 항목.
 */
public record ComboItem(int id, String name) {

    @Override
    public String toString() {
        return name;
    }

    /**
     * rows(0번 열 = id, 1번 열 = 이름)로 콤보를 다시 채운다.
     * 기준정보가 바뀌어도 바로 반영되도록 화면을 열 때마다 호출하며, 이전 선택은 유지한다.
     */
    public static void fill(JComboBox<ComboItem> box, String allLabel, List<Object[]> rows) {
        int selected = selectedId(box);
        box.removeAllItems();

        if (allLabel != null) box.addItem(new ComboItem(0, allLabel));
        for (Object[] r : rows) box.addItem(new ComboItem(((Number) r[0]).intValue(), String.valueOf(r[1])));

        select(box, selected);
    }

    public static int selectedId(JComboBox<ComboItem> box) {
        return box.getSelectedItem() instanceof ComboItem c ? c.id() : 0;
    }

    public static void select(JComboBox<ComboItem> box, int id) {
        for (int i = 0; i < box.getItemCount(); i++) {
            if (box.getItemAt(i).id() == id) {
                box.setSelectedIndex(i);
                return;
            }
        }
    }
}
