package com.nextfirst.plm.design.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.nextfirst.plm.design.entity.ModeOfPurchase;
import com.nextfirst.plm.design.entity.PartStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record DesignPartsRequest(
        Long mainAssemblyId,
        Long subAssemblyId,
        @NotBlank @Size(max = 50) String partNumber,
        @NotBlank @Size(max = 120) String partName,
        @NotNull @DecimalMin(value = "1") BigDecimal quantity,
        @Size(max = 2000) String description,
        @Size(max = 100) String make,
        @Size(max = 2048) String filePath,
        LocalDate startDate,
        LocalDate completedDate,
        ModeOfPurchase modeOfPurchase,
        PartStatus partStatus,
        Long version) {
    public DesignPartsRequest(
            Long mainAssemblyId, Long subAssemblyId, String partNumber, String partName,
            BigDecimal quantity, String description, String make, String filePath,
            LocalDate startDate, LocalDate completedDate,
            ModeOfPurchase modeOfPurchase, PartStatus partStatus) {
        this(mainAssemblyId, subAssemblyId, partNumber, partName, quantity, description, make,
                filePath, startDate, completedDate, modeOfPurchase, partStatus, null);
    }
}
