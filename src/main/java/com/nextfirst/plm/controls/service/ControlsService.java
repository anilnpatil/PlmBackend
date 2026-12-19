package com.nextfirst.plm.controls.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.parameters.P;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nextfirst.plm.auth.service.AuthAuditService;
import com.nextfirst.plm.controls.dto.ControlsStageResponse;
import com.nextfirst.plm.controls.dto.ControlsStageUpdateRequest;
import com.nextfirst.plm.controls.entity.ControlsProjectStage;
import com.nextfirst.plm.controls.entity.ControlsStage;
import com.nextfirst.plm.controls.entity.ControlsStageStatus;
import com.nextfirst.plm.controls.repository.ControlsProjectStageRepository;
import com.nextfirst.plm.project.entity.Projects;
import com.nextfirst.plm.project.exception.ProjectNotFoundException;
import com.nextfirst.plm.project.repository.ProjectRepository;

@Service
public class ControlsService {
    private final ControlsProjectStageRepository stageRepository;
    private final ProjectRepository projectRepository;
    private final AuthAuditService auditService;

    public ControlsService(
            ControlsProjectStageRepository stageRepository,
            ProjectRepository projectRepository,
            AuthAuditService auditService) {
        this.stageRepository = stageRepository;
        this.projectRepository = projectRepository;
        this.auditService = auditService;
    }

    @Transactional
    @PreAuthorize("@authorizationService.hasProjectPermission(authentication, #p0, 'CONTROLS_TASK_READ', 'CONTROLS')")
    public List<ControlsStageResponse> stages(@P("projectId") Long projectId, Authentication authentication) {
        Projects project = requireProject(projectId);
        List<ControlsProjectStage> existing = stageRepository.findByProjectIdOrderById(projectId);
        for (ControlsStage stage : ControlsStage.values()) {
            if (existing.stream().noneMatch(item -> item.getStage() == stage)) {
                ControlsProjectStage record = new ControlsProjectStage();
                record.setProject(project);
                record.setStage(stage);
                record.setStatus(ControlsStageStatus.NOT_STARTED);
                existing.add(stageRepository.save(record));
            }
        }
        existing.sort((left, right) -> Integer.compare(left.getStage().ordinal(), right.getStage().ordinal()));
        return existing.stream().map(this::toResponse).toList();
    }

    @Transactional
    @PreAuthorize("@authorizationService.hasProjectPermission(authentication, #p0, 'CONTROLS_TASK_UPDATE', 'CONTROLS')")
    public ControlsStageResponse update(
            @P("projectId") Long projectId,
            ControlsStage stage,
            ControlsStageUpdateRequest request,
            Authentication authentication) {
        Projects project = requireProject(projectId);
        ControlsProjectStage record = stageRepository.findByProjectIdAndStage(projectId, stage)
                .orElseGet(() -> {
                    ControlsProjectStage created = new ControlsProjectStage();
                    created.setProject(project);
                    created.setStage(stage);
                    created.setStatus(ControlsStageStatus.NOT_STARTED);
                    return created;
                });

        LocalDate today = LocalDate.now();
        ControlsStageStatus status = request.status();
        if (status == ControlsStageStatus.NOT_STARTED) {
            record.setStartDate(null);
            record.setCompleteDate(null);
        } else if (status == ControlsStageStatus.IN_PROGRESS) {
            if (record.getStatus() == ControlsStageStatus.COMPLETED) {
                throw new IllegalArgumentException("A completed stage cannot be moved back to in progress.");
            }
            if (record.getStartDate() == null) {
                record.setStartDate(today);
            }
            record.setCompleteDate(null);
        } else {
            if (record.getStatus() == ControlsStageStatus.NOT_STARTED && record.getStartDate() == null) {
                record.setStartDate(today);
            } else if (record.getStartDate() == null) {
                record.setStartDate(today);
            }
            if (today.isBefore(record.getStartDate())) {
                throw new IllegalArgumentException("Completion date cannot be before the start date.");
            }
            record.setCompleteDate(today);
        }
        record.setStatus(status);
        record = stageRepository.save(record);
        auditService.record(
                "CONTROLS_STAGE_UPDATED",
                "CONTROLS_PROJECT_STAGE",
                record.getId(),
                project.getProjectNumber() + " - " + stage.name() + " - " + status.name());
        return toResponse(record);
    }

    private Projects requireProject(Long projectId) {
        return projectRepository.findById(projectId)
                .orElseThrow(() -> new ProjectNotFoundException(projectId));
    }

    private ControlsStageResponse toResponse(ControlsProjectStage record) {
        return new ControlsStageResponse(
                record.getStage(), record.getStatus(), record.getStartDate(), record.getCompleteDate());
    }
}
