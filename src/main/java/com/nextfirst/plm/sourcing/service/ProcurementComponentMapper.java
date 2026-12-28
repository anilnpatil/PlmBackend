package com.nextfirst.plm.sourcing.service;

import com.nextfirst.plm.design.entity.DesignParts;
import com.nextfirst.plm.sourcing.dto.ProcurementComponentResponse;
import com.nextfirst.plm.sourcing.entity.ManufacturingComponentWorkflow;
import com.nextfirst.plm.sourcing.entity.ProjectStockItem;
import com.nextfirst.plm.sourcing.entity.PurchaseComponentWorkflow;
import com.nextfirst.plm.sourcing.entity.StoreStatus;

public final class ProcurementComponentMapper {
    private ProcurementComponentMapper() {
    }

    public static ProcurementComponentResponse from(DesignParts part, PurchaseComponentWorkflow workflow) {
        return from(part, workflow, null);
    }

    public static ProcurementComponentResponse from(
            DesignParts part, PurchaseComponentWorkflow workflow, ProjectStockItem stockItem) {
        return new ProcurementComponentResponse(
                part.getId(),
                workflow == null ? null : workflow.getId(),
                part.getPartNumber(),
                part.getPartName(),
                part.getMake(),
                part.getModeOfPurchase(),
                workflow == null || workflow.getSupplier() == null ? null : workflow.getSupplier().getId(),
                workflow == null || workflow.getSupplier() == null ? null : workflow.getSupplier().getName(),
                part.getQuantity(),
                part.getMainAssembly().getAssemblyNumber(),
                part.getMainAssembly().getName(),
                part.getSubAssembly() == null ? null : part.getSubAssembly().getAssemblyNumber(),
                part.getSubAssembly() == null ? null : part.getSubAssembly().getName(),
                part.getDescription(),
                part.getFilePath(),
                workflow == null ? null : workflow.getQuotationStatus(),
                workflow == null ? null : workflow.getQuotationNumber(),
                workflow == null ? null : workflow.getQuotationRequestedDate(),
                workflow == null ? null : workflow.getQuotationReceivedDate(),
                workflow == null ? null : workflow.getQuotationPrice(),
                workflow == null ? null : workflow.getNegotiationPrice(),
                workflow == null ? null : workflow.getFinalPrice(),
                workflow == null ? "INR" : workflow.getCurrencyCode(),
                workflow == null ? null : workflow.getPurchaseOrderStatus(),
                workflow == null ? null : workflow.getPurchaseOrderReleasedDate(),
                workflow == null ? null : workflow.getLeadTimeDays(),
                workflow == null ? null : workflow.getPartReceivingDate(),
                workflow == null ? null : workflow.getPartReceivedStatus(),
                workflow == null ? null : workflow.getStoreInwardNumber(),
                workflow == null ? null : workflow.getQualityStatus(),
                storeStatus(stockItem),
                stockItem == null ? null : stockItem.getUnavailabilityReason());
    }

    public static ProcurementComponentResponse from(DesignParts part, ManufacturingComponentWorkflow workflow) {
        return from(part, workflow, null);
    }

    public static ProcurementComponentResponse from(
            DesignParts part, ManufacturingComponentWorkflow workflow, ProjectStockItem stockItem) {
        return new ProcurementComponentResponse(
                part.getId(),
                workflow == null ? null : workflow.getId(),
                part.getPartNumber(),
                part.getPartName(),
                part.getMake(),
                part.getModeOfPurchase(),
                workflow == null || workflow.getSupplier() == null ? null : workflow.getSupplier().getId(),
                workflow == null || workflow.getSupplier() == null ? null : workflow.getSupplier().getName(),
                part.getQuantity(),
                part.getMainAssembly().getAssemblyNumber(),
                part.getMainAssembly().getName(),
                part.getSubAssembly() == null ? null : part.getSubAssembly().getAssemblyNumber(),
                part.getSubAssembly() == null ? null : part.getSubAssembly().getName(),
                part.getDescription(),
                part.getFilePath(),
                workflow == null ? null : workflow.getQuotationStatus(),
                workflow == null ? null : workflow.getQuotationNumber(),
                workflow == null ? null : workflow.getQuotationRequestedDate(),
                workflow == null ? null : workflow.getQuotationReceivedDate(),
                workflow == null ? null : workflow.getQuotationPrice(),
                workflow == null ? null : workflow.getNegotiationPrice(),
                workflow == null ? null : workflow.getFinalPrice(),
                workflow == null ? "INR" : workflow.getCurrencyCode(),
                workflow == null ? null : workflow.getPurchaseOrderStatus(),
                workflow == null ? null : workflow.getPurchaseOrderReleasedDate(),
                workflow == null ? null : workflow.getLeadTimeDays(),
                workflow == null ? null : workflow.getPartReceivingDate(),
                workflow == null ? null : workflow.getPartReceivedStatus(),
                workflow == null ? null : workflow.getStoreInwardNumber(),
                workflow == null ? null : workflow.getQualityStatus(),
                storeStatus(stockItem),
                stockItem == null ? null : stockItem.getUnavailabilityReason());
    }

    private static StoreStatus storeStatus(ProjectStockItem stockItem) {
        if (stockItem == null) {
            return StoreStatus.NOT_CHECKED;
        }
        return switch (stockItem.getAvailabilityStatus()) {
            case PENDING_CONFIRMATION -> StoreStatus.PENDING;
            case AVAILABLE -> StoreStatus.AVAILABLE;
            case UNAVAILABLE -> StoreStatus.NOT_AVAILABLE;
        };
    }
}
