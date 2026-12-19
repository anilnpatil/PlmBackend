package com.nextfirst.plm.receiving.controller;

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

import com.nextfirst.plm.receiving.dto.PartReceiptUpdateRequest;
import com.nextfirst.plm.receiving.service.ProjectReceivingService;
import com.nextfirst.plm.sourcing.dto.ProcurementComponentResponse;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/projects/{projectId}")
public class ProjectReceivingController {
    private final ProjectReceivingService receivingService;

    public ProjectReceivingController(ProjectReceivingService receivingService) {
        this.receivingService = receivingService;
    }

    @GetMapping({ "/receiving/components", "/store/components" })
    public List<ProcurementComponentResponse> receivingComponents(
            @P("projectId") @PathVariable Long projectId,
            Authentication authentication) {
        return receivingService.receivingComponents(projectId, authentication);
    }

    @PutMapping({ "/receiving/components/{designPartId}", "/store/components/{designPartId}" })
    @ResponseStatus(HttpStatus.OK)
    public ProcurementComponentResponse updateReceipt(
            @P("projectId") @PathVariable Long projectId,
            @PathVariable Long designPartId,
            @Valid @RequestBody PartReceiptUpdateRequest request,
            Authentication authentication) {
        return receivingService.updateReceipt(projectId, designPartId, request, authentication);
    }
}
