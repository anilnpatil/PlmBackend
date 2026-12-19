package com.nextfirst.plm.quality.controller;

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

import com.nextfirst.plm.quality.dto.QualityUpdateRequest;
import com.nextfirst.plm.quality.service.ProjectQualityService;
import com.nextfirst.plm.sourcing.dto.ProcurementComponentResponse;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/projects/{projectId}/quality")
public class ProjectQualityController {
    private final ProjectQualityService qualityService;

    public ProjectQualityController(ProjectQualityService qualityService) {
        this.qualityService = qualityService;
    }

    @GetMapping("/components")
    public List<ProcurementComponentResponse> qualityComponents(
            @P("projectId") @PathVariable Long projectId,
            Authentication authentication) {
        return qualityService.qualityComponents(projectId, authentication);
    }

    @PutMapping("/components/{designPartId}")
    @ResponseStatus(HttpStatus.OK)
    public ProcurementComponentResponse updateQuality(
            @P("projectId") @PathVariable Long projectId,
            @PathVariable Long designPartId,
            @Valid @RequestBody QualityUpdateRequest request,
            Authentication authentication) {
        return qualityService.updateQuality(projectId, designPartId, request, authentication);
    }
}
