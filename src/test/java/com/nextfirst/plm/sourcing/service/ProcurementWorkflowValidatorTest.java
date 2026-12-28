package com.nextfirst.plm.sourcing.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.nextfirst.plm.sourcing.dto.ProcurementWorkflowRequest;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderStatus;
import com.nextfirst.plm.sourcing.entity.QuotationStatus;

class ProcurementWorkflowValidatorTest {
    @Test
    void requiresSelectedSupplierBeforeUpdatingQuotationStatus() {
        ProcurementWorkflowRequest noSupplier = request(
                null,
                QuotationStatus.REQUESTED,
                LocalDate.of(2026, 10, 1),
                null,
                PurchaseOrderStatus.NOT_RELEASED,
                null);
        ProcurementWorkflowRequest noQuotation = request(
                null,
                QuotationStatus.NOT_REQUESTED,
                null,
                null,
                PurchaseOrderStatus.NOT_RELEASED,
                null);

        assertThrows(IllegalArgumentException.class, () -> ProcurementWorkflowValidator.validate(noSupplier));
        assertDoesNotThrow(() -> ProcurementWorkflowValidator.validate(noQuotation));
    }

    @Test
    void requiresDatesForRequestedAndReceivedQuotations() {
        ProcurementWorkflowRequest request = request(
                QuotationStatus.REQUESTED, null, null,
                PurchaseOrderStatus.NOT_RELEASED, null);

        assertThrows(IllegalArgumentException.class, () -> ProcurementWorkflowValidator.validate(request));
    }

    @Test
    void requiresReleaseDateWhenPoIsReleased() {
        ProcurementWorkflowRequest missingReleaseDate = request(
                QuotationStatus.NOT_REQUESTED, null, null,
                PurchaseOrderStatus.RELEASED, null);

        assertThrows(IllegalArgumentException.class,
                () -> ProcurementWorkflowValidator.validate(missingReleaseDate));
        assertDoesNotThrow(() -> ProcurementWorkflowValidator.validate(request(
                QuotationStatus.RECEIVED, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 3),
                PurchaseOrderStatus.RELEASED, LocalDate.of(2026, 10, 5))));
    }

    @Test
    void requiresAReceivedQuotationBeforePoRelease() {
        ProcurementWorkflowRequest quotationNotReceived = request(
                QuotationStatus.REQUESTED, LocalDate.of(2026, 10, 1), null,
                PurchaseOrderStatus.RELEASED, LocalDate.of(2026, 10, 5));

        assertThrows(IllegalArgumentException.class,
                () -> ProcurementWorkflowValidator.validate(quotationNotReceived));
    }

    @Test
    void requiresQuotationNumberAndUnitPricesBeforePurchasePoRelease() {
        ProcurementWorkflowRequest missingQuotationNumber = releaseRequest(
                " ", new BigDecimal("10.00"), new BigDecimal("9.00"));
        ProcurementWorkflowRequest missingQuotationUnitPrice = releaseRequest(
                "Q-101", null, new BigDecimal("9.00"));
        ProcurementWorkflowRequest missingNegotiationUnitPrice = releaseRequest(
                "Q-101", new BigDecimal("10.00"), null);
        ProcurementWorkflowRequest complete = releaseRequest(
                "Q-101", new BigDecimal("10.00"), new BigDecimal("9.00"));

        assertThrows(IllegalArgumentException.class,
                () -> ProcurementWorkflowValidator.validateReleaseDetails(missingQuotationNumber));
        assertThrows(IllegalArgumentException.class,
                () -> ProcurementWorkflowValidator.validateReleaseDetails(missingQuotationUnitPrice));
        assertThrows(IllegalArgumentException.class,
                () -> ProcurementWorkflowValidator.validateReleaseDetails(missingNegotiationUnitPrice));
        assertDoesNotThrow(() -> ProcurementWorkflowValidator.validateReleaseDetails(complete));
    }

    private ProcurementWorkflowRequest releaseRequest(
            String quotationNumber, BigDecimal quotationPrice, BigDecimal negotiationPrice) {
        return new ProcurementWorkflowRequest(
                1L,
                null,
                QuotationStatus.RECEIVED,
                quotationNumber,
                LocalDate.of(2026, 10, 1),
                LocalDate.of(2026, 10, 3),
                quotationPrice,
                negotiationPrice,
                null,
                PurchaseOrderStatus.RELEASED,
                LocalDate.of(2026, 10, 5),
                null);
    }

    private ProcurementWorkflowRequest request(
            QuotationStatus quotationStatus,
            LocalDate quotationRequestedDate,
            LocalDate quotationReceivedDate,
            PurchaseOrderStatus purchaseOrderStatus,
            LocalDate purchaseOrderReleasedDate) {
        return request(1L, quotationStatus, quotationRequestedDate, quotationReceivedDate,
                purchaseOrderStatus, purchaseOrderReleasedDate);
    }

    private ProcurementWorkflowRequest request(
            Long supplierId,
            QuotationStatus quotationStatus,
            LocalDate quotationRequestedDate,
            LocalDate quotationReceivedDate,
            PurchaseOrderStatus purchaseOrderStatus,
            LocalDate purchaseOrderReleasedDate) {
        return new ProcurementWorkflowRequest(
                supplierId,
                null,
                quotationStatus,
                null,
                quotationRequestedDate,
                quotationReceivedDate,
                null,
                null,
                null,
                purchaseOrderStatus,
                purchaseOrderReleasedDate,
                null);
    }
}
