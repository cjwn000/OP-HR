package hr.dto;

public record DepartmentDTO(
        int deptId,
        String deptName,
        String description,
        boolean active
) {}