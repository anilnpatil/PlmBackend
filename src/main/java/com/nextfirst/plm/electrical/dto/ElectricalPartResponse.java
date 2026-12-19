package com.nextfirst.plm.electrical.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import com.nextfirst.plm.electrical.entity.ElectricalModeOfPurchase;
import com.nextfirst.plm.electrical.entity.ElectricalPartStatus;

public record ElectricalPartResponse(
        Long id,
        Long assemblyId,
        String partNumber,
        String partName,
        BigDecimal quantity,
        String description,
        String make,
        ElectricalModeOfPurchase modeOfPurchase,
        ElectricalPartStatus partStatus,
        String createdBy,
        String filePath,
        LocalDate startDate,
        LocalDate completedDate,
        Instant createdAt,
        Long version) {
    public ElectricalPartResponse(
            Long id, Long assemblyId, String partNumber, String partName, BigDecimal quantity,
            String description, String make, ElectricalModeOfPurchase modeOfPurchase,
            ElectricalPartStatus partStatus, String createdBy, String filePath,
            LocalDate startDate, LocalDate completedDate, Instant createdAt) {
        this(id, assemblyId, partNumber, partName, quantity, description, make, modeOfPurchase,
                partStatus, createdBy, filePath, startDate, completedDate, createdAt, null);
    }
}
