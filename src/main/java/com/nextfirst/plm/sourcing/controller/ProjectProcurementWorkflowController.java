package com.nextfirst.plm.sourcing.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.parameters.P;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.nextfirst.plm.sourcing.dto.PartReceiptUpdateRequest;
import com.nextfirst.plm.sourcing.dto.ProcurementComponentResponse;
import com.nextfirst.plm.sourcing.dto.QualityUpdateRequest;
import com.nextfirst.plm.sourcing.service.ProjectProcurementWorkflowService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/projects/{projectId}")
public class ProjectProcurementWorkflowController {
    private final ProjectProcurementWorkflowService workflowService;

    public ProjectProcurementWorkflowController(ProjectProcurementWorkflowService workflowService) {
        this.workflowService = workflowService;
    }

    @GetMapping("/store/components")
    public List<ProcurementComponentResponse> storeComponents(
            @P("projectId") @PathVariable Long projectId,
            Authentication authentication) {
        return workflowService.storeComponents(projectId, authentication);
    }

    @PutMapping("/store/components/{designPartId}")
    @ResponseStatus(HttpStatus.OK)
    public ProcurementComponentResponse updateReceipt(
            @P("projectId") @PathVariable Long projectId,
            @PathVariable Long designPartId,
            @Valid @RequestBody PartReceiptUpdateRequest request,
            Authentication authentication) {
        return workflowService.updateReceipt(projectId, designPartId, request, authentication);
    }

    @GetMapping("/quality/components")
    public List<ProcurementComponentResponse> qualityComponents(
            @P("projectId") @PathVariable Long projectId,
            Authentication authentication) {
        return workflowService.qualityComponents(projectId, authentication);
    }

    @PutMapping("/quality/components/{designPartId}")
    @ResponseStatus(HttpStatus.OK)
    public ProcurementComponentResponse updateQuality(
            @P("projectId") @PathVariable Long projectId,
            @PathVariable Long designPartId,
            @Valid @RequestBody QualityUpdateRequest request,
            Authentication authentication) {
        return workflowService.updateQuality(projectId, designPartId, request, authentication);
    }
}
