package hr.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/** 직원의 기본급 이력 정보를 전달한다. */
public record SalaryHistoryDTO(int id, int employeeId, String employeeNo, String employeeName,
                               BigDecimal baseSalary, LocalDate effectiveFrom,
                               LocalDate effectiveTo, String reason, String positionName, String employmentTypeName,
                               String payType, long confirmedPayrollCount) { }
