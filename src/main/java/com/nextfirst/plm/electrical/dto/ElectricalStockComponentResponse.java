package com.nextfirst.plm.electrical.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.nextfirst.plm.sourcing.entity.AvailabilityStatus;

public record ElectricalStockComponentResponse(
        Long electricalPartId,
        Long stockItemId,
        String partNumber,
        String partName,
        BigDecimal quantity,
        String mainAssemblyNumber,
        String subAssemblyNumber,
        String description,
        String filePath,
        BigDecimal totalWeightKg,
        AvailabilityStatus availabilityStatus,
        String unavailabilityReason,
        String confirmedBy,
        Instant confirmedAt,
        Long version,
        boolean storeCheck) {
}
