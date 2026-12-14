package com.nextfirst.plm.electrical.dto;

import com.nextfirst.plm.sourcing.entity.PartReceivedStatus;

import jakarta.validation.constraints.NotNull;

public record ElectricalReceiptUpdateRequest(@NotNull PartReceivedStatus partReceivedStatus) {
}
