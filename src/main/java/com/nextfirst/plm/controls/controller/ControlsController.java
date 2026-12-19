package com.nextfirst.plm.controls.controller;

import java.util.List;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.nextfirst.plm.controls.dto.ControlsStageResponse;
import com.nextfirst.plm.controls.dto.ControlsStageUpdateRequest;
import com.nextfirst.plm.controls.entity.ControlsStage;
import com.nextfirst.plm.controls.service.ControlsService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/projects/{projectId}/controls")
public class ControlsController {
    private final ControlsService controlsService;

    public ControlsController(ControlsService controlsService) {
        this.controlsService = controlsService;
    }

    @GetMapping("/stages")
    public List<ControlsStageResponse> stages(
            @PathVariable Long projectId,
            Authentication authentication) {
        return controlsService.stages(projectId, authentication);
    }

    @PutMapping("/stages/{stage}")
    public ControlsStageResponse update(
            @PathVariable Long projectId,
            @PathVariable ControlsStage stage,
            @Valid @RequestBody ControlsStageUpdateRequest request,
            Authentication authentication) {
        return controlsService.update(projectId, stage, request, authentication);
    }
}
