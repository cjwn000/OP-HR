package hr.dto;

import java.time.LocalDate;
import java.time.LocalTime;

/** 근무표 정보를 전달한다. */
public record WorkScheduleDTO(int id, String name, LocalTime start, LocalTime end,
                              int breakMinutes, LocalDate effectiveFrom,
                              LocalDate effectiveTo, boolean active, long usageCount) { }
