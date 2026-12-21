package com.nextfirst.plm.receiving.service;

import java.time.LocalDate;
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
import com.nextfirst.plm.electrical.entity.ElectricalProcurementWorkflow;
import com.nextfirst.plm.electrical.repository.ElectricalPartRepository;
import com.nextfirst.plm.electrical.repository.ElectricalProcurementWorkflowRepository;
import com.nextfirst.plm.electrical.service.ElectricalProcurementComponentMapper;
import com.nextfirst.plm.electrical.service.ElectricalProcurementPartValidator;
import com.nextfirst.plm.project.exception.ProjectNotFoundException;
import com.nextfirst.plm.project.repository.ProjectRepository;
import com.nextfirst.plm.receiving.dto.ElectricalReceiptUpdateRequest;
import com.nextfirst.plm.sourcing.entity.PartReceivedStatus;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderStatus;
import com.nextfirst.plm.sourcing.entity.QualityStatus;

@Service
public class ElectricalReceivingService {
    private final ElectricalPartRepository partRepository;
    private final ElectricalProcurementWorkflowRepository procurementRepository;
    private final ProjectRepository projectRepository;
    private final AuthAuditService auditService;
    private final ElectricalProcurementPartValidator partValidator;

    public ElectricalReceivingService(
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
    @PreAuthorize("@authorizationService.hasProjectPermission(authentication, #p0, 'RECEIVING_READ', 'RECEIVING')")
    public List<ElectricalProcurementComponentResponse> receivingComponents(
            @P("projectId") Long projectId, Authentication authentication) {
        requireProject(projectId);
        return List.of(
                receivingComponents(projectId, ElectricalModeOfPurchase.PURCHASE),
                receivingComponents(projectId, ElectricalModeOfPurchase.MANUFACTURE))
                .stream().flatMap(List::stream).toList();
    }

    @Transactional
    @PreAuthorize("@authorizationService.hasProjectPermission(authentication, #p0, 'RECEIVING_MANAGE', 'RECEIVING')")
    public ElectricalProcurementComponentResponse updateReceipt(
            @P("projectId") Long projectId,
            Long electricalPartId,
            ElectricalReceiptUpdateRequest request,
            Authentication authentication) {
        ElectricalPart part = partValidator.requireReadyProcurementPart(projectId, electricalPartId);
        ElectricalProcurementWorkflow workflow = procurementRepository
                .findByElectricalPartIdAndWorkflowType(electricalPartId, part.getModeOfPurchase())
                .orElseThrow(() -> new IllegalArgumentException(
                        "The purchase order must be released before receiving."));
        if (workflow.getPurchaseOrderStatus() != PurchaseOrderStatus.RELEASED) {
            throw new IllegalArgumentException("The purchase order must be released before receiving.");
        }
        if (workflow.getPartReceivedStatus() != request.partReceivedStatus()) {
            workflow.setPartReceivingDate(request.partReceivedStatus() == PartReceivedStatus.NOT_RECEIVED
                    ? null : LocalDate.now());
        }
        workflow.setPartReceivedStatus(request.partReceivedStatus());
        workflow.setStoreInwardNumber(request.storeInwardNumber());
        if (request.partReceivedStatus() != PartReceivedStatus.RECEIVED) {
            workflow.setQualityStatus(QualityStatus.PENDING);
            workflow.setStoreInwardNumber(null);
        }
        workflow = procurementRepository.save(workflow);
        auditService.record("ELECTRICAL_RECEIPT_UPDATED",
                "ELECTRICAL_PROCUREMENT_WORKFLOW", workflow.getId(), part.getPartNumber());
        return ElectricalProcurementComponentMapper.from(part, workflow);
    }

    private List<ElectricalProcurementComponentResponse> receivingComponents(
            Long projectId, ElectricalModeOfPurchase mode) {
        List<ElectricalPart> parts = partRepository.findReadyForReceiving(
                projectId, mode, com.nextfirst.plm.electrical.entity.ElectricalPartStatus.READY_TO_PURCHASE,
                PurchaseOrderStatus.RELEASED);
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
}
