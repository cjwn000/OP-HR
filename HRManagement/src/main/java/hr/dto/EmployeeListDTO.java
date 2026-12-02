package hr.dto;

import java.time.LocalDate;

public record EmployeeListDTO(
        int employeeId,
        String employeeNo,
        String name,
        String department,
        String position,
        String employmentType,
        String phone,
        LocalDate hireDate,
        LocalDate contractEnd,
        String status
) {}