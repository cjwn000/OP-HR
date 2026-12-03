package hr.dto;

/**
 * departments 테이블의 부서 정보를 담는 DTO.
 *
 * ADM-05 부서 목록과 등록·수정 화면에서 사용한다.
 */
public record DepartmentDTO(

        // 부서 고유번호 (PRIMARY KEY)
        int deptId,

        // 부서명
        String deptName,

        // 부서 설명 (NULL 가능)
        String description,

        // 부서 활성 여부 (is_active)
        boolean active
) {}