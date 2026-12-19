package com.nextfirst.plm.receiving.controller;

import java.util.List;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.parameters.P;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nextfirst.plm.electrical.dto.ElectricalProcurementComponentResponse;
import com.nextfirst.plm.receiving.dto.ElectricalReceiptUpdateRequest;
import com.nextfirst.plm.receiving.service.ElectricalReceivingService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/projects/{projectId}/electrical/receiving")
public class ElectricalReceivingController {
    private final ElectricalReceivingService receivingService;

    public ElectricalReceivingController(ElectricalReceivingService receivingService) {
        this.receivingService = receivingService;
    }

    @GetMapping("/components")
    public List<ElectricalProcurementComponentResponse> receivingComponents(
            @P("projectId") @PathVariable Long projectId,
            Authentication authentication) {
        return receivingService.receivingComponents(projectId, authentication);
    }

    @PutMapping("/components/{electricalPartId}")
    public ElectricalProcurementComponentResponse updateReceipt(
            @P("projectId") @PathVariable Long projectId,
            @PathVariable Long electricalPartId,
            @Valid @RequestBody ElectricalReceiptUpdateRequest request,
            Authentication authentication) {
        return receivingService.updateReceipt(projectId, electricalPartId, request, authentication);
    }
}
