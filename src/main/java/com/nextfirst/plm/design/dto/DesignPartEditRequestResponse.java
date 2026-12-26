package com.nextfirst.plm.design.dto;

import java.time.Instant;

import com.nextfirst.plm.design.entity.DesignPartEditRequestStatus;
import com.nextfirst.plm.design.entity.ModeOfPurchase;

public record DesignPartEditRequestResponse(
        Long id,
        Long designPartId,
        String partNumber,
        String partName,
        String mainAssemblyNumber,
        String mainAssemblyName,
        String subAssemblyNumber,
        String subAssemblyName,
        ModeOfPurchase modeOfPurchase,
        String requestedBy,
        String reason,
        DesignPartEditRequestStatus status,
        Instant requestedAt,
        String reviewedBy,
        Instant reviewedAt,
        String reviewComment) {
}
