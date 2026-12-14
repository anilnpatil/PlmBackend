package com.nextfirst.plm.sourcing.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.parameters.P;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nextfirst.plm.auth.service.AuthAuditService;
import com.nextfirst.plm.design.entity.DesignParts;
import com.nextfirst.plm.design.entity.ModeOfPurchase;
import com.nextfirst.plm.design.entity.PartStatus;
import com.nextfirst.plm.design.exception.DesignResourceNotFoundException;
import com.nextfirst.plm.design.repository.DesignPartsRepository;
import com.nextfirst.plm.project.exception.ProjectNotFoundException;
import com.nextfirst.plm.project.repository.ProjectRepository;
import com.nextfirst.plm.sourcing.dto.PartReceiptUpdateRequest;
import com.nextfirst.plm.sourcing.dto.ProcurementComponentResponse;
import com.nextfirst.plm.sourcing.dto.QualityUpdateRequest;
import com.nextfirst.plm.sourcing.entity.ManufacturingComponentWorkflow;
import com.nextfirst.plm.sourcing.entity.PartReceivedStatus;
import com.nextfirst.plm.sourcing.entity.PurchaseComponentWorkflow;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderStatus;
import com.nextfirst.plm.sourcing.entity.QualityStatus;
import com.nextfirst.plm.sourcing.repository.ManufacturingComponentWorkflowRepository;
import com.nextfirst.plm.sourcing.repository.PurchaseComponentWorkflowRepository;

@Service
public class ProjectProcurementWorkflowService {
    private final DesignPartsRepository designPartsRepository;
    private final PurchaseComponentWorkflowRepository purchaseWorkflowRepository;
    private final ManufacturingComponentWorkflowRepository manufacturingWorkflowRepository;
    private final ProjectRepository projectRepository;
    private final AuthAuditService auditService;

    public ProjectProcurementWorkflowService(
            DesignPartsRepository designPartsRepository,
            PurchaseComponentWorkflowRepository purchaseWorkflowRepository,
            ManufacturingComponentWorkflowRepository manufacturingWorkflowRepository,
            ProjectRepository projectRepository,
            AuthAuditService auditService) {
        this.designPartsRepository = designPartsRepository;
        this.purchaseWorkflowRepository = purchaseWorkflowRepository;
        this.manufacturingWorkflowRepository = manufacturingWorkflowRepository;
        this.projectRepository = projectRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("@authorizationService.hasProjectPermission(authentication, #p0, 'STORE_RECEIPT_READ', 'STORE')")
    public List<ProcurementComponentResponse> storeComponents(
            @P("projectId") Long projectId, Authentication authentication) {
        return readyComponents(projectId, false);
    }

    @Transactional
    @PreAuthorize("@authorizationService.hasProjectPermission(authentication, #p0, 'STORE_RECEIPT_MANAGE', 'STORE')")
    public ProcurementComponentResponse updateReceipt(
            @P("projectId") Long projectId,
            Long designPartId,
            PartReceiptUpdateRequest request,
            Authentication authentication) {
        DesignParts part = requireProcurementPart(projectId, designPartId);
        if (part.getModeOfPurchase() == ModeOfPurchase.MANUFACTURE) {
            ManufacturingComponentWorkflow workflow = manufacturingWorkflowRepository.findByDesignPartId(designPartId)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "The purchase order must be released before receiving."));
            requireReleasedOrder(workflow.getPurchaseOrderStatus());
            workflow.setPartReceivingDate(receivingDate(
                    workflow.getPartReceivedStatus(), workflow.getPartReceivingDate(), request.partReceivedStatus()));
            workflow.setPartReceivedStatus(request.partReceivedStatus());
            if (request.partReceivedStatus() != PartReceivedStatus.RECEIVED) {
                workflow.setQualityStatus(QualityStatus.PENDING);
            }
            workflow = manufacturingWorkflowRepository.save(workflow);
            auditService.record("MANUFACTURING_RECEIPT_UPDATED",
                    "MANUFACTURING_COMPONENT_WORKFLOW", workflow.getId(), part.getPartNumber());
            return ProcurementComponentMapper.from(part, workflow);
        }

        PurchaseComponentWorkflow workflow = purchaseWorkflowRepository.findByDesignPartId(designPartId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "The purchase order must be released before receiving."));
        requireReleasedOrder(workflow.getPurchaseOrderStatus());
        workflow.setPartReceivingDate(receivingDate(
                workflow.getPartReceivedStatus(), workflow.getPartReceivingDate(), request.partReceivedStatus()));
        workflow.setPartReceivedStatus(request.partReceivedStatus());
        if (request.partReceivedStatus() != PartReceivedStatus.RECEIVED) {
            workflow.setQualityStatus(QualityStatus.PENDING);
        }
        workflow = purchaseWorkflowRepository.save(workflow);
        auditService.record("PURCHASE_RECEIPT_UPDATED",
                "PURCHASE_COMPONENT_WORKFLOW", workflow.getId(), part.getPartNumber());
        return ProcurementComponentMapper.from(part, workflow);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("@authorizationService.hasProjectPermission(authentication, #p0, 'PROJECT_QUALITY_READ', 'QUALITY')")
    public List<ProcurementComponentResponse> qualityComponents(
            @P("projectId") Long projectId, Authentication authentication) {
        return readyComponents(projectId, true);
    }

    @Transactional
    @PreAuthorize("@authorizationService.hasProjectPermission(authentication, #p0, 'PROJECT_QUALITY_UPDATE', 'QUALITY')")
    public ProcurementComponentResponse updateQuality(
            @P("projectId") Long projectId,
            Long designPartId,
            QualityUpdateRequest request,
            Authentication authentication) {
        DesignParts part = requireProcurementPart(projectId, designPartId);
        if (part.getModeOfPurchase() == ModeOfPurchase.MANUFACTURE) {
            ManufacturingComponentWorkflow workflow = manufacturingWorkflowRepository.findByDesignPartId(designPartId)
                    .orElseThrow(ProjectProcurementWorkflowService::qualityNotReady);
            requireQualityReady(workflow.getPurchaseOrderStatus(), workflow.getPartReceivedStatus());
            workflow.setQualityStatus(request.qualityStatus());
            workflow = manufacturingWorkflowRepository.save(workflow);
            auditService.record("MANUFACTURING_QUALITY_UPDATED",
                    "MANUFACTURING_COMPONENT_WORKFLOW", workflow.getId(), part.getPartNumber());
            return ProcurementComponentMapper.from(part, workflow);
        }

        PurchaseComponentWorkflow workflow = purchaseWorkflowRepository.findByDesignPartId(designPartId)
                .orElseThrow(ProjectProcurementWorkflowService::qualityNotReady);
        requireQualityReady(workflow.getPurchaseOrderStatus(), workflow.getPartReceivedStatus());
        workflow.setQualityStatus(request.qualityStatus());
        workflow = purchaseWorkflowRepository.save(workflow);
        auditService.record("PURCHASE_QUALITY_UPDATED",
                "PURCHASE_COMPONENT_WORKFLOW", workflow.getId(), part.getPartNumber());
        return ProcurementComponentMapper.from(part, workflow);
    }

    private List<ProcurementComponentResponse> readyComponents(Long projectId, boolean quality) {
        requireProject(projectId);
        List<DesignParts> purchaseParts = designPartsRepository.findReadyForMode(
                projectId, ModeOfPurchase.PURCHASE, PartStatus.READY_TO_PURCHASE, true);
        List<DesignParts> manufacturingParts = designPartsRepository.findReadyForMode(
                projectId, ModeOfPurchase.MANUFACTURE, PartStatus.READY_TO_PURCHASE, false);
        Map<Long, PurchaseComponentWorkflow> purchaseWorkflows = purchaseParts.isEmpty()
                ? Map.of()
                : purchaseWorkflowRepository.findByDesignPartIdIn(partIds(purchaseParts)).stream()
                        .collect(Collectors.toMap(
                                workflow -> workflow.getDesignPart().getId(), Function.identity()));
        Map<Long, ManufacturingComponentWorkflow> manufacturingWorkflows = manufacturingParts.isEmpty()
                ? Map.of()
                : manufacturingWorkflowRepository.findByDesignPartIdIn(partIds(manufacturingParts)).stream()
                        .collect(Collectors.toMap(
                                workflow -> workflow.getDesignPart().getId(), Function.identity()));

        return Stream.concat(
                        purchaseParts.stream().map(part ->
                                ProcurementComponentMapper.from(part, purchaseWorkflows.get(part.getId()))),
                        manufacturingParts.stream().map(part ->
                                ProcurementComponentMapper.from(part, manufacturingWorkflows.get(part.getId()))))
                .filter(component -> component.purchaseOrderStatus() == PurchaseOrderStatus.RELEASED)
                .filter(component -> !quality || component.partReceivedStatus() == PartReceivedStatus.RECEIVED)
                .toList();
    }

    private DesignParts requireProcurementPart(Long projectId, Long designPartId) {
        requireProject(projectId);
        DesignParts part = designPartsRepository.findByIdAndMainAssemblyProjectId(designPartId, projectId)
                .orElseThrow(() -> new DesignResourceNotFoundException("Part", designPartId));
        if (part.getPartStatus() != PartStatus.READY_TO_PURCHASE
                || (part.getModeOfPurchase() != null
                        && part.getModeOfPurchase() != ModeOfPurchase.PURCHASE
                        && part.getModeOfPurchase() != ModeOfPurchase.MANUFACTURE)) {
            throw new IllegalArgumentException("Only purchase or manufacturing parts ready for purchase can be received.");
        }
        return part;
    }

    private void requireProject(Long projectId) {
        projectRepository.findById(projectId).orElseThrow(() -> new ProjectNotFoundException(projectId));
    }

    private static List<Long> partIds(List<DesignParts> parts) {
        return parts.stream().map(DesignParts::getId).toList();
    }

    private static LocalDate receivingDate(
            PartReceivedStatus currentStatus, LocalDate currentDate, PartReceivedStatus nextStatus) {
        if (currentStatus == nextStatus) {
            return currentDate;
        }
        return nextStatus == PartReceivedStatus.NOT_RECEIVED ? null : LocalDate.now();
    }

    private static void requireReleasedOrder(PurchaseOrderStatus status) {
        if (status != PurchaseOrderStatus.RELEASED) {
            throw new IllegalArgumentException("The purchase order must be released before receiving.");
        }
    }

    private static void requireQualityReady(PurchaseOrderStatus orderStatus, PartReceivedStatus receivedStatus) {
        if (orderStatus != PurchaseOrderStatus.RELEASED || receivedStatus != PartReceivedStatus.RECEIVED) {
            throw qualityNotReady();
        }
    }

    private static IllegalArgumentException qualityNotReady() {
        return new IllegalArgumentException(
                "The PO must be released and the part fully received before quality inspection.");
    }
}
