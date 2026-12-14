package hr.dto;

/** ADM-05 부서 관리 화면에서 조회하거나 저장할 부서 정보. */
public record DepartmentDTO(
        int deptId,
        String deptName,
        String description,
        boolean active
) {}