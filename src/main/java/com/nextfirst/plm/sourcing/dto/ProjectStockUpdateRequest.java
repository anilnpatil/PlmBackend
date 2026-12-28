package com.nextfirst.plm.sourcing.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

public record ProjectStockUpdateRequest(
        @DecimalMin(value = "0.0", inclusive = true) BigDecimal totalWeightKg,
        @NotNull Boolean available,
        String unavailabilityReason,
        Long version) {
}
