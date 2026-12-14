package com.nextfirst.plm.electrical.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.nextfirst.plm.assembly.entity.AssemblyStatus;
import com.nextfirst.plm.electrical.entity.ElectricalModeOfPurchase;

public record ElectricalAssemblyComponentResponse(
        Long electricalPartId,
        Long mainAssemblyId,
        String mainAssemblyNumber,
        String mainAssemblyName,
        Long subAssemblyId,
        String subAssemblyNumber,
        String subAssemblyName,
        String partNumber,
        String partName,
        String filePath,
        BigDecimal quantity,
        ElectricalModeOfPurchase modeOfPurchase,
        LocalDate partReceivingDate,
        LocalDate assemblyStartDate,
        LocalDate assemblyCompleteDate,
        AssemblyStatus assemblyStatus) {
}
