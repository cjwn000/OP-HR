package hr.dto;

import java.math.BigDecimal;

public record LeaveTypeDTO(
        int leaveTypeId,
        String leaveName,
        boolean paid,
        BigDecimal annualLimit,
        boolean active
) {}