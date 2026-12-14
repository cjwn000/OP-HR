package hr.dto;

/**
 * 직원 폼의 부서·직급·고용형태 콤보박스에 표시하는 항목.
 */
public record ReferenceOptionDTO(
        // DB에 저장할 참조 ID
        int id,

        // 콤보박스에 표시할 이름
        String name
) {
    @Override
    public String toString() {
        return name;
    }
}