package com.nextfirst.plm.electrical.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.nextfirst.plm.electrical.entity.ElectricalModeOfPurchase;
import com.nextfirst.plm.electrical.entity.ElectricalPartStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ElectricalPartRequest(
        @NotNull @Positive Long assemblyId,
        @NotBlank @Size(max = 50) String partNumber,
        @NotBlank @Size(max = 120) String partName,
        @NotNull @Positive BigDecimal quantity,
        @Size(max = 2000) String description,
        @Size(max = 100) String make,
        @Size(max = 2048) String filePath,
        LocalDate startDate,
        LocalDate completedDate,
        ElectricalModeOfPurchase modeOfPurchase,
        ElectricalPartStatus partStatus,
        Long version) {
    public ElectricalPartRequest(
            Long assemblyId, String partNumber, String partName, BigDecimal quantity,
            String description, String make, String filePath, LocalDate startDate,
            LocalDate completedDate, ElectricalModeOfPurchase modeOfPurchase,
            ElectricalPartStatus partStatus) {
        this(assemblyId, partNumber, partName, quantity, description, make, filePath,
                startDate, completedDate, modeOfPurchase, partStatus, null);
    }
}
