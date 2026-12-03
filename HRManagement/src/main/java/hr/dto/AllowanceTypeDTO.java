package hr.dto;

import java.math.BigDecimal;

public record AllowanceTypeDTO(
        int id,
        String name,
        String calculationType,
        BigDecimal defaultAmount,
        BigDecimal multiplier,
        boolean taxable,
        String description,
        boolean active
) {}