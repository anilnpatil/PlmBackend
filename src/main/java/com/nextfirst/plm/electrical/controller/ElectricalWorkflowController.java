package com.nextfirst.plm.electrical.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.parameters.P;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.nextfirst.plm.electrical.dto.ElectricalAssemblyComponentResponse;
import com.nextfirst.plm.electrical.dto.ElectricalQualityUpdateRequest;
import com.nextfirst.plm.electrical.dto.ElectricalProcurementComponentResponse;
import com.nextfirst.plm.electrical.dto.ElectricalReceiptUpdateRequest;
import com.nextfirst.plm.electrical.dto.ElectricalStockComponentResponse;
import com.nextfirst.plm.electrical.service.ElectricalWorkflowService;
import com.nextfirst.plm.sourcing.dto.ProcurementWorkflowRequest;
import com.nextfirst.plm.sourcing.dto.ProjectStockUpdateRequest;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/projects/{projectId}/electrical")
public class ElectricalWorkflowController {
    private final ElectricalWorkflowService workflowService;

    public ElectricalWorkflowController(ElectricalWorkflowService workflowService) {
        this.workflowService = workflowService;
    }

    @GetMapping("/purchase/components")
    public List<ElectricalProcurementComponentResponse> purchaseComponents(
            @P("projectId") @PathVariable Long projectId,
            Authentication authentication) {
        return workflowService.purchaseComponents(projectId, authentication);
    }

    @PutMapping("/purchase/components/{electricalPartId}")
    public ElectricalProcurementComponentResponse updatePurchaseComponent(
            @P("projectId") @PathVariable Long projectId,
            @PathVariable Long electricalPartId,
            @Valid @RequestBody ProcurementWorkflowRequest request,
            Authentication authentication) {
        return workflowService.updatePurchaseComponent(projectId, electricalPartId, request, authentication);
    }

    @GetMapping("/receiving/components")
    public List<ElectricalProcurementComponentResponse> receivingComponents(
            @P("projectId") @PathVariable Long projectId,
            Authentication authentication) {
        return workflowService.receivingComponents(projectId, authentication);
    }

    @PutMapping("/receiving/components/{electricalPartId}")
    public ElectricalProcurementComponentResponse updateReceipt(
            @P("projectId") @PathVariable Long projectId,
            @PathVariable Long electricalPartId,
            @Valid @RequestBody ElectricalReceiptUpdateRequest request,
            Authentication authentication) {
        return workflowService.updateReceipt(projectId, electricalPartId, request, authentication);
    }

    @GetMapping("/quality/components")
    public List<ElectricalProcurementComponentResponse> qualityComponents(
            @P("projectId") @PathVariable Long projectId,
            Authentication authentication) {
        return workflowService.qualityComponents(projectId, authentication);
    }

    @PutMapping("/quality/components/{electricalPartId}")
    public ElectricalProcurementComponentResponse updateQuality(
            @P("projectId") @PathVariable Long projectId,
            @PathVariable Long electricalPartId,
            @Valid @RequestBody ElectricalQualityUpdateRequest request,
            Authentication authentication) {
        return workflowService.updateQuality(projectId, electricalPartId, request, authentication);
    }

    @GetMapping("/manufacturing/components")
    public List<ElectricalProcurementComponentResponse> manufacturingComponents(
            @P("projectId") @PathVariable Long projectId,
            Authentication authentication) {
        return workflowService.manufacturingComponents(projectId, authentication);
    }

    @PutMapping("/manufacturing/components/{electricalPartId}")
    public ElectricalProcurementComponentResponse updateManufacturingComponent(
            @P("projectId") @PathVariable Long projectId,
            @PathVariable Long electricalPartId,
            @Valid @RequestBody ProcurementWorkflowRequest request,
            Authentication authentication) {
        return workflowService.updateManufacturingComponent(projectId, electricalPartId, request, authentication);
    }

    @GetMapping("/stock/components")
    public List<ElectricalStockComponentResponse> stockComponents(
            @P("projectId") @PathVariable Long projectId,
            Authentication authentication) {
        return workflowService.stockComponents(projectId, authentication);
    }

    @PutMapping("/stock/components/{electricalPartId}")
    public ElectricalStockComponentResponse updateStock(
            @P("projectId") @PathVariable Long projectId,
            @PathVariable Long electricalPartId,
            @Valid @RequestBody ProjectStockUpdateRequest request,
            Authentication authentication) {
        return workflowService.updateStock(projectId, electricalPartId, request, authentication);
    }

    @GetMapping("/assembly/components")
    public List<ElectricalAssemblyComponentResponse> assemblyComponents(
            @P("projectId") @PathVariable Long projectId,
            Authentication authentication) {
        return workflowService.assemblyComponents(projectId, authentication);
    }

    @PostMapping("/assembly/components/{electricalPartId}/start")
    @ResponseStatus(HttpStatus.OK)
    public ElectricalAssemblyComponentResponse startAssembly(
            @P("projectId") @PathVariable Long projectId,
            @PathVariable Long electricalPartId,
            Authentication authentication) {
        return workflowService.startAssembly(projectId, electricalPartId, authentication);
    }

    @PostMapping("/assembly/components/{electricalPartId}/complete")
    @ResponseStatus(HttpStatus.OK)
    public ElectricalAssemblyComponentResponse completeAssembly(
            @P("projectId") @PathVariable Long projectId,
            @PathVariable Long electricalPartId,
            Authentication authentication) {
        return workflowService.completeAssembly(projectId, electricalPartId, authentication);
    }
}
