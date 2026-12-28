package com.nextfirst.plm.electrical.service;

import com.nextfirst.plm.electrical.dto.ElectricalProcurementComponentResponse;
import com.nextfirst.plm.electrical.entity.ElectricalAssembly;
import com.nextfirst.plm.electrical.entity.ElectricalPart;
import com.nextfirst.plm.electrical.entity.ElectricalProcurementWorkflow;
import com.nextfirst.plm.sourcing.entity.StoreStatus;

public final class ElectricalProcurementComponentMapper {
    private ElectricalProcurementComponentMapper() {
    }

    public static ElectricalProcurementComponentResponse from(
            ElectricalPart part, ElectricalProcurementWorkflow workflow) {
        ElectricalAssembly assembly = part.getAssembly();
        ElectricalAssembly mainAssembly = assembly.getParentAssembly() == null
                ? assembly : assembly.getParentAssembly();
        ElectricalAssembly subAssembly = assembly.getParentAssembly() == null ? null : assembly;
        return new ElectricalProcurementComponentResponse(
                part.getId(),
                workflow == null ? null : workflow.getId(),
                part.getPartNumber(),
                part.getPartName(),
                part.getMake(),
                part.getModeOfPurchase(),
                workflow == null || workflow.getSupplier() == null ? null : workflow.getSupplier().getId(),
                workflow == null || workflow.getSupplier() == null ? null : workflow.getSupplier().getName(),
                part.getQuantity(),
                mainAssembly.getAssemblyNumber(),
                mainAssembly.getName(),
                subAssembly == null ? null : subAssembly.getAssemblyNumber(),
                subAssembly == null ? null : subAssembly.getName(),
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
                StoreStatus.NOT_CHECKED,
                null);
    }
}
