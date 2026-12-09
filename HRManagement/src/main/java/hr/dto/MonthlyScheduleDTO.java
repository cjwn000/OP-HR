package hr.dto;

import java.time.LocalDate;

/** 직원별 일자별 근무표 배정 정보. */
public record MonthlyScheduleDTO(int employeeId, String employeeNo, String name, LocalDate date, String scheduleName, String status) {}
