package com.nextfirst.plm.sourcing.service;

import com.nextfirst.plm.sourcing.dto.ProcurementWorkflowRequest;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderStatus;
import com.nextfirst.plm.sourcing.entity.QuotationStatus;

public final class ProcurementWorkflowValidator {
    private ProcurementWorkflowValidator() {
    }

    public static void validate(ProcurementWorkflowRequest request) {
        if (request.quotationStatus() != QuotationStatus.NOT_REQUESTED
                && request.supplierId() == null
                && (request.supplierName() == null || request.supplierName().isBlank())) {
            throw new IllegalArgumentException("Select a supplier before updating quotation status");
        }
        if (request.quotationStatus() != QuotationStatus.NOT_REQUESTED
                && request.quotationRequestedDate() == null) {
            throw new IllegalArgumentException("A quotation request date is required once a quotation is requested");
        }
        if (request.quotationStatus() == QuotationStatus.RECEIVED
                && request.quotationReceivedDate() == null) {
            throw new IllegalArgumentException("A quotation received date is required when the quotation is received");
        }
        if (request.quotationRequestedDate() != null
                && request.quotationReceivedDate() != null
                && request.quotationReceivedDate().isBefore(request.quotationRequestedDate())) {
            throw new IllegalArgumentException("Quotation received date cannot be before its request date");
        }
        if (request.purchaseOrderStatus() == PurchaseOrderStatus.RELEASED
                && request.purchaseOrderReleasedDate() == null) {
            throw new IllegalArgumentException("A purchase order release date is required when the PO is released");
        }
        if (request.purchaseOrderStatus() == PurchaseOrderStatus.RELEASED
                && request.quotationStatus() != QuotationStatus.RECEIVED) {
            throw new IllegalArgumentException(
                    "A supplier quotation must be received before the purchase order can be released");
        }
    }

    public static void validateReleaseDetails(ProcurementWorkflowRequest request) {
        if (request.quotationNumber() == null || request.quotationNumber().isBlank()) {
            throw new IllegalArgumentException("A quotation number is required before the PO can be released");
        }
        if (request.quotationPrice() == null) {
            throw new IllegalArgumentException("A quotation unit price is required before the PO can be released");
        }
        if (request.negotiationPrice() == null) {
            throw new IllegalArgumentException("A negotiation unit price is required before the PO can be released");
        }
    }
}
