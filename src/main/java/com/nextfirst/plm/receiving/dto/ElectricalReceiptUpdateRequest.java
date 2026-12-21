package com.nextfirst.plm.receiving.dto;

import com.nextfirst.plm.sourcing.entity.PartReceivedStatus;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ElectricalReceiptUpdateRequest(
        @NotNull PartReceivedStatus partReceivedStatus,
        @Size(max = 100) String storeInwardNumber) {
}
