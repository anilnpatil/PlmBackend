package com.nextfirst.plm.sourcing.controller;

import java.util.List;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.parameters.P;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.http.HttpStatus;

import com.nextfirst.plm.sourcing.dto.PurchaseOrderCreateRequest;
import com.nextfirst.plm.sourcing.dto.PurchaseOrderPartsUpdateRequest;
import com.nextfirst.plm.sourcing.dto.PurchaseOrderDocumentResponse;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderDiscipline;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderFlow;
import com.nextfirst.plm.sourcing.service.PurchaseOrderService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/projects/{projectId}/purchase-orders")
public class PurchaseOrderController {
    private final PurchaseOrderService purchaseOrderService;

    public PurchaseOrderController(PurchaseOrderService purchaseOrderService) {
        this.purchaseOrderService = purchaseOrderService;
    }

    @GetMapping
    public List<PurchaseOrderDocumentResponse> list(
            @P("projectId") @PathVariable Long projectId,
            @RequestParam PurchaseOrderDiscipline discipline,
            @RequestParam(defaultValue = "PURCHASE") PurchaseOrderFlow workflowType,
            Authentication authentication) {
        return purchaseOrderService.list(projectId, discipline, workflowType, authentication);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public List<PurchaseOrderDocumentResponse> createDrafts(
            @P("projectId") @PathVariable Long projectId,
            @RequestParam PurchaseOrderDiscipline discipline,
            @RequestParam(defaultValue = "PURCHASE") PurchaseOrderFlow workflowType,
            @Valid @RequestBody PurchaseOrderCreateRequest request,
            Authentication authentication) {
        return purchaseOrderService.createDrafts(projectId, discipline, workflowType, request, authentication);
    }

    @GetMapping("/{documentId}/pdf")
    public ResponseEntity<byte[]> pdf(
            @P("projectId") @PathVariable Long projectId,
            @PathVariable Long documentId,
            @RequestParam PurchaseOrderDiscipline discipline,
            @RequestParam(defaultValue = "PURCHASE") PurchaseOrderFlow workflowType,
            Authentication authentication) {
        byte[] content = purchaseOrderService.pdf(projectId, documentId, discipline, workflowType, authentication);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename("purchase-order-" + documentId + ".pdf").build().toString())
                .body(content);
    }

    @PostMapping("/{documentId}/release")
    public PurchaseOrderDocumentResponse release(
            @P("projectId") @PathVariable Long projectId,
            @PathVariable Long documentId,
            @RequestParam PurchaseOrderDiscipline discipline,
            @RequestParam(defaultValue = "PURCHASE") PurchaseOrderFlow workflowType,
            Authentication authentication) {
        return purchaseOrderService.release(projectId, documentId, discipline, workflowType, authentication);
    }

    @PostMapping("/{documentId}/refresh")
    public PurchaseOrderDocumentResponse refresh(
            @P("projectId") @PathVariable Long projectId,
            @PathVariable Long documentId,
            @RequestParam PurchaseOrderDiscipline discipline,
            @RequestParam(defaultValue = "PURCHASE") PurchaseOrderFlow workflowType,
            Authentication authentication) {
        return purchaseOrderService.refresh(projectId, documentId, discipline, workflowType, authentication);
    }

    @PutMapping("/{documentId}/parts")
    public PurchaseOrderDocumentResponse updateParts(
            @P("projectId") @PathVariable Long projectId,
            @PathVariable Long documentId,
            @RequestParam PurchaseOrderDiscipline discipline,
            @RequestParam(defaultValue = "PURCHASE") PurchaseOrderFlow workflowType,
            @Valid @RequestBody PurchaseOrderPartsUpdateRequest request,
            Authentication authentication) {
        return purchaseOrderService.updateParts(
                projectId, documentId, discipline, workflowType, request.componentIds(), authentication);
    }
}
