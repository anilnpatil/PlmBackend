package com.nextfirst.plm.sourcing.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.nextfirst.plm.sourcing.entity.PurchaseOrderStatus;
import com.nextfirst.plm.sourcing.entity.QuotationStatus;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Positive;

public record ProcurementWorkflowRequest(
        @DecimalMin(value = "0.001") BigDecimal quantity,
        @Positive Long supplierId,
        @Deprecated
        @Size(max = 150) String supplierName,
        @NotNull QuotationStatus quotationStatus,
        @Size(max = 100) String quotationNumber,
        LocalDate quotationRequestedDate,
        LocalDate quotationReceivedDate,
        @DecimalMin(value = "0.0", inclusive = true) BigDecimal quotationPrice,
        @DecimalMin(value = "0.0", inclusive = true) BigDecimal negotiationPrice,
        @DecimalMin(value = "0.0", inclusive = true) BigDecimal finalPrice,
        @NotNull PurchaseOrderStatus purchaseOrderStatus,
        LocalDate purchaseOrderReleasedDate,
        @PositiveOrZero Integer leadTimeDays) {

    public ProcurementWorkflowRequest(
            Long supplierId,
            String supplierName,
            QuotationStatus quotationStatus,
            String quotationNumber,
            LocalDate quotationRequestedDate,
            LocalDate quotationReceivedDate,
            BigDecimal quotationPrice,
            BigDecimal negotiationPrice,
            BigDecimal finalPrice,
            PurchaseOrderStatus purchaseOrderStatus,
            LocalDate purchaseOrderReleasedDate,
            Integer leadTimeDays) {
        this(null, supplierId, supplierName, quotationStatus, quotationNumber,
                quotationRequestedDate, quotationReceivedDate, quotationPrice,
                negotiationPrice, finalPrice, purchaseOrderStatus,
                purchaseOrderReleasedDate, leadTimeDays);
    }
}
