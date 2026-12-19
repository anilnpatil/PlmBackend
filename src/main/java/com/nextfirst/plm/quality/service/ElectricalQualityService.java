package com.nextfirst.plm.quality.service;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.parameters.P;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nextfirst.plm.auth.service.AuthAuditService;
import com.nextfirst.plm.electrical.dto.ElectricalProcurementComponentResponse;
import com.nextfirst.plm.electrical.entity.ElectricalModeOfPurchase;
import com.nextfirst.plm.electrical.entity.ElectricalPart;
import com.nextfirst.plm.electrical.entity.ElectricalPartStatus;
import com.nextfirst.plm.electrical.entity.ElectricalProcurementWorkflow;
import com.nextfirst.plm.electrical.repository.ElectricalPartRepository;
import com.nextfirst.plm.electrical.repository.ElectricalProcurementWorkflowRepository;
import com.nextfirst.plm.electrical.service.ElectricalProcurementComponentMapper;
import com.nextfirst.plm.electrical.service.ElectricalProcurementPartValidator;
import com.nextfirst.plm.project.exception.ProjectNotFoundException;
import com.nextfirst.plm.project.repository.ProjectRepository;
import com.nextfirst.plm.quality.dto.ElectricalQualityUpdateRequest;
import com.nextfirst.plm.sourcing.entity.PartReceivedStatus;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderStatus;

@Service
public class ElectricalQualityService {
    private final ElectricalPartRepository partRepository;
    private final ElectricalProcurementWorkflowRepository procurementRepository;
    private final ProjectRepository projectRepository;
    private final AuthAuditService auditService;
    private final ElectricalProcurementPartValidator partValidator;

    public ElectricalQualityService(
            ElectricalPartRepository partRepository,
            ElectricalProcurementWorkflowRepository procurementRepository,
            ProjectRepository projectRepository,
            AuthAuditService auditService,
            ElectricalProcurementPartValidator partValidator) {
        this.partRepository = partRepository;
        this.procurementRepository = procurementRepository;
        this.projectRepository = projectRepository;
        this.auditService = auditService;
        this.partValidator = partValidator;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("@authorizationService.hasProjectPermission(authentication, #p0, 'ELECTRICAL_QUALITY_READ', 'ELECTRICAL_QUALITY')")
    public List<ElectricalProcurementComponentResponse> qualityComponents(
            @P("projectId") Long projectId, Authentication authentication) {
        requireProject(projectId);
        return List.of(
                qualityComponents(projectId, ElectricalModeOfPurchase.PURCHASE),
                qualityComponents(projectId, ElectricalModeOfPurchase.MANUFACTURE))
                .stream().flatMap(List::stream).toList();
    }

    @Transactional
    @PreAuthorize("@authorizationService.hasProjectPermission(authentication, #p0, 'ELECTRICAL_QUALITY_UPDATE', 'ELECTRICAL_QUALITY')")
    public ElectricalProcurementComponentResponse updateQuality(
            @P("projectId") Long projectId,
            Long electricalPartId,
            ElectricalQualityUpdateRequest request,
            Authentication authentication) {
        ElectricalPart part = partValidator.requireReadyProcurementPart(projectId, electricalPartId);
        ElectricalProcurementWorkflow workflow = procurementRepository
                .findByElectricalPartIdAndWorkflowType(electricalPartId, part.getModeOfPurchase())
                .orElseThrow(ElectricalQualityService::qualityNotReady);
        if (workflow.getPurchaseOrderStatus() != PurchaseOrderStatus.RELEASED
                || workflow.getPartReceivedStatus() != PartReceivedStatus.RECEIVED) {
            throw qualityNotReady();
        }
        workflow.setQualityStatus(request.qualityStatus());
        workflow = procurementRepository.save(workflow);
        auditService.record("ELECTRICAL_QUALITY_UPDATED",
                "ELECTRICAL_PROCUREMENT_WORKFLOW", workflow.getId(), part.getPartNumber());
        return ElectricalProcurementComponentMapper.from(part, workflow);
    }

    private List<ElectricalProcurementComponentResponse> qualityComponents(
            Long projectId, ElectricalModeOfPurchase mode) {
        List<ElectricalPart> parts = partRepository.findReadyForQuality(
                projectId, mode, ElectricalPartStatus.READY_TO_PURCHASE,
                PurchaseOrderStatus.RELEASED, PartReceivedStatus.RECEIVED);
        return procurementComponents(parts, mode);
    }

    private List<ElectricalProcurementComponentResponse> procurementComponents(
            List<ElectricalPart> parts, ElectricalModeOfPurchase mode) {
        Map<Long, ElectricalProcurementWorkflow> workflows = parts.isEmpty()
                ? Map.of()
                : procurementRepository.findByElectricalPartIdInAndWorkflowType(
                                parts.stream().map(ElectricalPart::getId).toList(), mode)
                        .stream()
                        .collect(Collectors.toMap(
                                workflow -> workflow.getElectricalPart().getId(), Function.identity()));
        return parts.stream()
                .map(part -> ElectricalProcurementComponentMapper.from(part, workflows.get(part.getId())))
                .toList();
    }

    private void requireProject(Long projectId) {
        projectRepository.findById(projectId).orElseThrow(() -> new ProjectNotFoundException(projectId));
    }

    private static IllegalArgumentException qualityNotReady() {
        return new IllegalArgumentException(
                "The PO must be released and the part fully received before quality inspection.");
    }
}
