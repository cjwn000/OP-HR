package hr.dto;

import java.math.BigDecimal;

public record PositionPanelDTO(
        int positionId,
        String positionName,
        BigDecimal baseSalary,
        String description,
        boolean active
) {}