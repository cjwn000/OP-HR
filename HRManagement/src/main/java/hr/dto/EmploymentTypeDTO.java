package hr.dto;

/** 고용형태 정보를 전달한다. */
public record EmploymentTypeDTO(int id, String name, String payType,
                                Integer contractMonths, String description, boolean active, long usageCount) { }
