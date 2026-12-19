package com.nextfirst.plm.quality.controller;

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
import com.nextfirst.plm.quality.dto.ElectricalQualityUpdateRequest;
import com.nextfirst.plm.quality.service.ElectricalQualityService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/projects/{projectId}/electrical/quality")
public class ElectricalQualityController {
    private final ElectricalQualityService qualityService;

    public ElectricalQualityController(ElectricalQualityService qualityService) {
        this.qualityService = qualityService;
    }

    @GetMapping("/components")
    public List<ElectricalProcurementComponentResponse> qualityComponents(
            @P("projectId") @PathVariable Long projectId,
            Authentication authentication) {
        return qualityService.qualityComponents(projectId, authentication);
    }

    @PutMapping("/components/{electricalPartId}")
    public ElectricalProcurementComponentResponse updateQuality(
            @P("projectId") @PathVariable Long projectId,
            @PathVariable Long electricalPartId,
            @Valid @RequestBody ElectricalQualityUpdateRequest request,
            Authentication authentication) {
        return qualityService.updateQuality(projectId, electricalPartId, request, authentication);
    }
}
