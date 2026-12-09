package com.nextfirst.plm.iolist.controller;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.parameters.P;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nextfirst.plm.iolist.dto.ProjectIoListRequest;
import com.nextfirst.plm.iolist.dto.ProjectIoListResponse;
import com.nextfirst.plm.iolist.service.ProjectIoListService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/projects/{projectId}/io-list")
public class ProjectIoListController {
    private final ProjectIoListService ioListService;

    public ProjectIoListController(ProjectIoListService ioListService) {
        this.ioListService = ioListService;
    }

    @GetMapping
    public ProjectIoListResponse getIoList(@P("projectId") @PathVariable Long projectId) {
        return ioListService.getIoList(projectId);
    }

    @PutMapping
    public ProjectIoListResponse saveIoList(
            @P("projectId") @PathVariable Long projectId,
            @Valid @RequestBody ProjectIoListRequest request,
            Authentication authentication) {
        return ioListService.saveIoList(projectId, request, authentication);
    }
}
