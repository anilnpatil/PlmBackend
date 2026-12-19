package com.nextfirst.plm.receiving.dto;

import com.nextfirst.plm.sourcing.entity.PartReceivedStatus;

import jakarta.validation.constraints.NotNull;

public record PartReceiptUpdateRequest(
        @NotNull PartReceivedStatus partReceivedStatus) {
}
