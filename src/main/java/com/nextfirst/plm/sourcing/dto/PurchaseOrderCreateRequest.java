package com.nextfirst.plm.sourcing.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record PurchaseOrderCreateRequest(
        @NotEmpty @Size(max = 500) List<@NotNull @Positive Long> componentIds,
        @NotNull LocalDate orderDate,
        @NotNull @Size(max = 500) Map<@Positive Long, @Size(max = 500) String> quotationReferences,
        @NotNull @Size(max = 1000) Map<@Positive Long, @Size(max = 20) String> hsnSacByComponent,
        @Size(max = 500) String paymentTerms,
        @Size(max = 200) String dispatchThrough,
        @Size(max = 500) String deliveryTerms,
        LocalDate dueDate,
        @NotBlank @Size(max = 20) String unitOfMeasure,
        @Size(max = 4000) String termsAndConditions) {
}
