package com.nextfirst.plm.sourcing.dto;

import java.util.List;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record PurchaseOrderPartsUpdateRequest(
        @NotNull @Size(max = 500) List<@NotNull @Positive Long> componentIds) {
}
