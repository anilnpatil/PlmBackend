package com.nextfirst.plm.electrical.dto;

import java.math.BigDecimal;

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
        AvailabilityStatus availabilityStatus) {
}
