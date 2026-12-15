package com.nextfirst.plm.sourcing.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.nextfirst.plm.sourcing.entity.PurchaseOrderDiscipline;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderDocument;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderDocumentStatus;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderFlow;

public record PurchaseOrderDocumentResponse(
        Long id,
        String poNumber,
        Long projectId,
        String projectNumber,
        String projectName,
        String supplierName,
        PurchaseOrderDiscipline discipline,
        PurchaseOrderFlow workflowType,
        PurchaseOrderDocumentStatus status,
        LocalDate orderDate,
        BigDecimal totalAmount,
        int lineCount,
        List<Long> componentIds,
        String fileName,
        Instant createdAt,
        Instant releasedAt) {
    public static PurchaseOrderDocumentResponse from(PurchaseOrderDocument document) {
        return new PurchaseOrderDocumentResponse(
                document.getId(),
                document.getPoNumber(),
                document.getProject().getId(),
                document.getProject().getProjectNumber(),
                document.getProject().getProjectName(),
                document.getSupplier() == null ? "Supplier unavailable" : document.getSupplier().getName(),
                document.getDiscipline(),
                document.getWorkflowType(),
                document.getStatus(),
                document.getOrderDate(),
                document.getTotalAmount(),
                document.getLines().size(),
                document.getLines().stream().map(line -> line.getComponentId()).toList(),
                document.getFileName(),
                document.getCreatedAt(),
                document.getReleasedAt());
    }
}
