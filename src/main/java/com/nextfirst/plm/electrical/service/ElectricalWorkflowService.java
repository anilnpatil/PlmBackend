package com.nextfirst.plm.electrical.service;

import java.time.LocalDate;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.parameters.P;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.OptimisticLockException;
import com.nextfirst.plm.assembly.entity.AssemblyStatus;
import com.nextfirst.plm.auth.service.AuthAuditService;
import com.nextfirst.plm.electrical.dto.ElectricalAssemblyComponentResponse;
import com.nextfirst.plm.electrical.dto.ElectricalProcurementComponentResponse;
import com.nextfirst.plm.electrical.dto.ElectricalStockComponentResponse;
import com.nextfirst.plm.electrical.entity.ElectricalAssembly;
import com.nextfirst.plm.electrical.entity.ElectricalAssemblyWorkflow;
import com.nextfirst.plm.electrical.entity.ElectricalModeOfPurchase;
import com.nextfirst.plm.electrical.entity.ElectricalPart;
import com.nextfirst.plm.electrical.entity.ElectricalPartStatus;
import com.nextfirst.plm.electrical.entity.ElectricalProcurementWorkflow;
import com.nextfirst.plm.electrical.entity.ElectricalStockItem;
import com.nextfirst.plm.electrical.exception.ElectricalResourceNotFoundException;
import com.nextfirst.plm.electrical.repository.ElectricalAssemblyWorkflowRepository;
import com.nextfirst.plm.electrical.repository.ElectricalPartRepository;
import com.nextfirst.plm.electrical.repository.ElectricalProcurementWorkflowRepository;
import com.nextfirst.plm.electrical.repository.ElectricalStockItemRepository;
import com.nextfirst.plm.project.exception.ProjectNotFoundException;
import com.nextfirst.plm.project.repository.ProjectRepository;
import com.nextfirst.plm.sourcing.dto.ProcurementWorkflowRequest;
import com.nextfirst.plm.sourcing.dto.ProjectStockUpdateRequest;
import com.nextfirst.plm.sourcing.entity.AvailabilityStatus;
import com.nextfirst.plm.sourcing.entity.PartReceivedStatus;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderStatus;
import com.nextfirst.plm.sourcing.entity.QualityStatus;
import com.nextfirst.plm.sourcing.entity.QuotationStatus;
import com.nextfirst.plm.sourcing.service.ProcurementPriceCalculator;
import com.nextfirst.plm.sourcing.service.ProcurementWorkflowValidator;
import com.nextfirst.plm.sourcing.service.SupplierSelectionResolver;
import com.nextfirst.plm.supplier.entity.SupplierServiceType;

@Service
public class ElectricalWorkflowService {
    private static final ElectricalPartStatus READY_STATUS = ElectricalPartStatus.READY_TO_PURCHASE;
    private static final ElectricalPartStatus STOCK_READY_STATUS = ElectricalPartStatus.AVAILABLE_IN_STOCK;

    private final ElectricalPartRepository partRepository;
    private final ElectricalProcurementWorkflowRepository procurementRepository;
    private final ElectricalStockItemRepository stockRepository;
    private final ElectricalAssemblyWorkflowRepository assemblyWorkflowRepository;
    private final ProjectRepository projectRepository;
    private final AuthAuditService auditService;
    private final SupplierSelectionResolver supplierSelectionResolver;

    public ElectricalWorkflowService(
            ElectricalPartRepository partRepository,
            ElectricalProcurementWorkflowRepository procurementRepository,
            ElectricalStockItemRepository stockRepository,
            ElectricalAssemblyWorkflowRepository assemblyWorkflowRepository,
            ProjectRepository projectRepository,
            AuthAuditService auditService,
            SupplierSelectionResolver supplierSelectionResolver) {
        this.partRepository = partRepository;
        this.procurementRepository = procurementRepository;
        this.stockRepository = stockRepository;
        this.assemblyWorkflowRepository = assemblyWorkflowRepository;
        this.projectRepository = projectRepository;
        this.auditService = auditService;
        this.supplierSelectionResolver = supplierSelectionResolver;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("@authorizationService.hasProjectPermission(authentication, #p0, 'PURCHASE_COMPONENTS_READ', 'ELECTRICAL_PURCHASE')")
    public List<ElectricalProcurementComponentResponse> purchaseComponents(
            @P("projectId") Long projectId, Authentication authentication) {
        return procurementComponents(projectId, ElectricalModeOfPurchase.PURCHASE);
    }

    @Transactional
    @PreAuthorize("@authorizationService.hasProjectPermission(authentication, #p0, 'PURCHASE_COMPONENTS_UPDATE', 'ELECTRICAL_PURCHASE')")
    public ElectricalProcurementComponentResponse updatePurchaseComponent(
            @P("projectId") Long projectId,
            Long electricalPartId,
            ProcurementWorkflowRequest request,
            Authentication authentication) {
        return updateProcurementComponent(
                projectId, electricalPartId, request, ElectricalModeOfPurchase.PURCHASE,
                SupplierServiceType.PURCHASE, "ELECTRICAL_PURCHASE_WORKFLOW");
    }

    @Transactional(readOnly = true)
    @PreAuthorize("@authorizationService.hasProjectPermission(authentication, #p0, 'MANUFACTURING_COMPONENTS_READ', 'ELECTRICAL_MANUFACTURING')")
    public List<ElectricalProcurementComponentResponse> manufacturingComponents(
            @P("projectId") Long projectId, Authentication authentication) {
        return procurementComponents(projectId, ElectricalModeOfPurchase.MANUFACTURE);
    }

    @Transactional
    @PreAuthorize("@authorizationService.hasProjectPermission(authentication, #p0, 'MANUFACTURING_COMPONENTS_UPDATE', 'ELECTRICAL_MANUFACTURING')")
    public ElectricalProcurementComponentResponse updateManufacturingComponent(
            @P("projectId") Long projectId,
            Long electricalPartId,
            ProcurementWorkflowRequest request,
            Authentication authentication) {
        return updateProcurementComponent(
                projectId, electricalPartId, request, ElectricalModeOfPurchase.MANUFACTURE,
                SupplierServiceType.MANUFACTURING, "ELECTRICAL_MANUFACTURING_WORKFLOW");
    }

    @Transactional(readOnly = true)
    @PreAuthorize("@authorizationService.hasProjectPermission(authentication, #p0, 'PROJECT_STOCK_READ', 'STOCK')")
    public List<ElectricalStockComponentResponse> stockComponents(
            @P("projectId") Long projectId, Authentication authentication) {
        requireProject(projectId);
        List<ElectricalPart> parts = partRepository.findReadyForMode(
                projectId, ElectricalModeOfPurchase.STOCK, STOCK_READY_STATUS);
        Map<Long, ElectricalStockItem> stockItems = parts.isEmpty()
                ? Map.of()
                : stockRepository.findByElectricalPartIdIn(partIds(parts)).stream()
                        .collect(Collectors.toMap(item -> item.getElectricalPart().getId(), Function.identity()));
        return parts.stream()
                .map(part -> stockResponse(part, stockItems.get(part.getId())))
                .toList();
    }

    @Transactional
    @PreAuthorize("@authorizationService.hasProjectPermission(authentication, #p0, 'PROJECT_STOCK_UPDATE', 'STOCK')")
    public ElectricalStockComponentResponse updateStock(
            @P("projectId") Long projectId,
            Long electricalPartId,
            ProjectStockUpdateRequest request,
            Authentication authentication) {
        ElectricalPart part = requireReadyPart(projectId, electricalPartId, ElectricalModeOfPurchase.STOCK);
        ElectricalStockItem stockItem = stockRepository.findByElectricalPartId(electricalPartId)
                .orElseGet(ElectricalStockItem::new);
        boolean created = stockItem.getId() == null;
        validateStockDecision(part, stockItem, request);
        stockItem.setElectricalPart(part);
        stockItem.setTotalWeightKg(request.totalWeightKg());
        stockItem.setRequiredQuantity(part.getQuantity());
        boolean unavailable = !request.available();
        stockItem.setAvailabilityStatus(unavailable
                ? AvailabilityStatus.UNAVAILABLE
                : AvailabilityStatus.AVAILABLE);
        stockItem.setUnavailabilityReason(unavailable
                ? blankToNull(request.unavailabilityReason())
                : null);
        stockItem.setConfirmedBy(authentication.getName());
        stockItem.setConfirmedAt(Instant.now());
        stockItem = stockRepository.save(stockItem);
        auditService.record(created ? "ELECTRICAL_STOCK_ITEM_CREATED" : "ELECTRICAL_STOCK_ITEM_UPDATED",
                "ELECTRICAL_STOCK_ITEM", stockItem.getId(),
                part.getPartNumber() + ": " + stockItem.getAvailabilityStatus());
        if (unavailable) {
            ElectricalPartStatus previousStatus = part.getPartStatus();
            part.setModeOfPurchase(ElectricalModeOfPurchase.PURCHASE);
            part.setPartStatus(READY_STATUS);
            part.setCompletedDate(LocalDate.now());
            partRepository.save(part);
            auditService.record("ELECTRICAL_PART_RETURNED_TO_PURCHASE", "ELECTRICAL_PART",
                    part.getId(), part.getPartNumber() + ": " + previousStatus
                            + " -> " + READY_STATUS);
        }
        return stockResponse(part, stockItem);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("@authorizationService.hasProjectPermission(authentication, #p0, 'ELECTRICAL_READ', 'ELECTRICAL_ASSEMBLY')")
    public List<ElectricalAssemblyComponentResponse> assemblyComponents(
            @P("projectId") Long projectId, Authentication authentication) {
        requireProject(projectId);
        List<ElectricalPart> parts = eligibleAssemblyParts(projectId);
        if (parts.isEmpty()) {
            return List.of();
        }
        Map<Long, ElectricalAssemblyWorkflow> assemblyWorkflows = assemblyWorkflowRepository
                .findByElectricalPartIdIn(partIds(parts)).stream()
                .collect(Collectors.toMap(workflow -> workflow.getElectricalPart().getId(), Function.identity()));
        Map<Long, ElectricalProcurementWorkflow> procurementWorkflows = List.of(
                        ElectricalModeOfPurchase.PURCHASE, ElectricalModeOfPurchase.MANUFACTURE).stream()
                .flatMap(mode -> procurementRepository
                        .findByElectricalPartIdInAndWorkflowType(partIds(parts), mode).stream())
                .collect(Collectors.toMap(
                        workflow -> workflow.getElectricalPart().getId(), Function.identity()));
        return parts.stream()
                .map(part -> assemblyResponse(
                        part, assemblyWorkflows.get(part.getId()), procurementWorkflows.get(part.getId())))
                .toList();
    }

    @Transactional
    @PreAuthorize("@authorizationService.hasProjectPermission(authentication, #p0, 'ELECTRICAL_UPDATE', 'ELECTRICAL_ASSEMBLY')")
    public ElectricalAssemblyComponentResponse startAssembly(
            @P("projectId") Long projectId,
            Long electricalPartId,
            Authentication authentication) {
        ElectricalPart part = requireAssemblyEligiblePart(projectId, electricalPartId);
        ElectricalAssemblyWorkflow workflow = assemblyWorkflowRepository.findByElectricalPartId(electricalPartId)
                .orElseGet(ElectricalAssemblyWorkflow::new);
        if (workflow.getAssemblyStatus() != AssemblyStatus.NOT_STARTED
                || workflow.getAssemblyStartDate() != null
                || workflow.getAssemblyCompleteDate() != null) {
            throw new IllegalArgumentException("Electrical assembly work has already been started.");
        }
        workflow.setElectricalPart(part);
        workflow.setAssemblyStartDate(LocalDate.now());
        workflow.setAssemblyStatus(AssemblyStatus.IN_PROGRESS);
        workflow = assemblyWorkflowRepository.save(workflow);
        auditService.record("ELECTRICAL_ASSEMBLY_WORKFLOW_STARTED",
                "ELECTRICAL_ASSEMBLY_WORKFLOW", workflow.getId(), part.getPartNumber());
        return assemblyResponse(part, workflow);
    }

    @Transactional
    @PreAuthorize("@authorizationService.hasProjectPermission(authentication, #p0, 'ELECTRICAL_UPDATE', 'ELECTRICAL_ASSEMBLY')")
    public ElectricalAssemblyComponentResponse completeAssembly(
            @P("projectId") Long projectId,
            Long electricalPartId,
            Authentication authentication) {
        ElectricalPart part = requireAssemblyEligiblePart(projectId, electricalPartId);
        ElectricalAssemblyWorkflow workflow = assemblyWorkflowRepository.findByElectricalPartId(electricalPartId)
                .orElseThrow(() -> new IllegalArgumentException("Start electrical assembly before completing it."));
        if (workflow.getAssemblyStatus() != AssemblyStatus.IN_PROGRESS
                || workflow.getAssemblyStartDate() == null
                || workflow.getAssemblyCompleteDate() != null) {
            throw new IllegalArgumentException("Only in-progress electrical assembly work can be completed.");
        }
        LocalDate completedToday = LocalDate.now();
        if (completedToday.isBefore(workflow.getAssemblyStartDate())) {
            throw new IllegalArgumentException("Electrical assembly completion date cannot be before its start date.");
        }
        workflow.setAssemblyCompleteDate(completedToday);
        workflow.setAssemblyStatus(AssemblyStatus.COMPLETED);
        workflow = assemblyWorkflowRepository.save(workflow);
        auditService.record("ELECTRICAL_ASSEMBLY_WORKFLOW_COMPLETED",
                "ELECTRICAL_ASSEMBLY_WORKFLOW", workflow.getId(), part.getPartNumber());
        return assemblyResponse(part, workflow);
    }

    private List<ElectricalProcurementComponentResponse> procurementComponents(
            Long projectId, ElectricalModeOfPurchase mode) {
        requireProject(projectId);
        List<ElectricalPart> parts = partRepository.findReadyForMode(projectId, mode, READY_STATUS);
        return procurementComponents(parts, mode);
    }

    private List<ElectricalProcurementComponentResponse> procurementComponents(
            List<ElectricalPart> parts, ElectricalModeOfPurchase mode) {
        Map<Long, ElectricalProcurementWorkflow> workflows = parts.isEmpty()
                ? Map.of()
                : procurementRepository.findByElectricalPartIdInAndWorkflowType(partIds(parts), mode).stream()
                        .collect(Collectors.toMap(
                                workflow -> workflow.getElectricalPart().getId(), Function.identity()));
        return parts.stream()
                .map(part -> procurementResponse(part, workflows.get(part.getId())))
                .toList();
    }

    private ElectricalProcurementComponentResponse updateProcurementComponent(
            Long projectId,
            Long electricalPartId,
            ProcurementWorkflowRequest request,
            ElectricalModeOfPurchase mode,
            SupplierServiceType supplierType,
            String auditPrefix) {
        ProcurementWorkflowValidator.validate(request);
        ElectricalPart part = requireReadyPart(projectId, electricalPartId, mode);
        ElectricalProcurementWorkflow workflow = procurementRepository
                .findByElectricalPartIdAndWorkflowType(electricalPartId, mode)
                .orElseGet(ElectricalProcurementWorkflow::new);
        if (request.purchaseOrderStatus() == PurchaseOrderStatus.RELEASED) {
            ProcurementWorkflowValidator.validateReleaseDetails(request);
        }
        boolean created = workflow.getId() == null;
        workflow.setElectricalPart(part);
        workflow.setWorkflowType(mode);
        workflow.setSupplier(supplierSelectionResolver.resolve(
                request.supplierId(), request.supplierName(), supplierType));
        workflow.setQuotationStatus(request.quotationStatus());
        workflow.setQuotationNumber(request.quotationNumber());
        workflow.setQuotationRequestedDate(request.quotationRequestedDate());
        workflow.setQuotationReceivedDate(request.quotationReceivedDate());
        workflow.setQuotationPrice(request.quotationPrice());
        workflow.setNegotiationPrice(request.negotiationPrice());
        workflow.setFinalPrice(ProcurementPriceCalculator.calculateFinalPrice(
                request.negotiationPrice(), part.getQuantity()));
        workflow.setPurchaseOrderStatus(request.purchaseOrderStatus());
        workflow.setPurchaseOrderReleasedDate(request.purchaseOrderReleasedDate());
        workflow.setLeadTimeDays(request.leadTimeDays());
        workflow = procurementRepository.save(workflow);
        auditService.record(created ? auditPrefix + "_CREATED" : auditPrefix + "_UPDATED",
                "ELECTRICAL_PROCUREMENT_WORKFLOW", workflow.getId(), part.getPartNumber());
        return procurementResponse(part, workflow);
    }

    private ElectricalProcurementComponentResponse procurementResponse(
            ElectricalPart part, ElectricalProcurementWorkflow workflow) {
        ElectricalAssembly assembly = part.getAssembly();
        ElectricalAssembly mainAssembly = assembly.getParentAssembly() == null
                ? assembly : assembly.getParentAssembly();
        ElectricalAssembly subAssembly = assembly.getParentAssembly() == null ? null : assembly;
        return new ElectricalProcurementComponentResponse(
                part.getId(),
                workflow == null ? null : workflow.getId(),
                part.getPartNumber(),
                part.getPartName(),
                part.getMake(),
                part.getModeOfPurchase(),
                workflow == null || workflow.getSupplier() == null ? null : workflow.getSupplier().getId(),
                workflow == null || workflow.getSupplier() == null ? null : workflow.getSupplier().getName(),
                part.getQuantity(),
                mainAssembly.getAssemblyNumber(),
                mainAssembly.getName(),
                subAssembly == null ? null : subAssembly.getAssemblyNumber(),
                subAssembly == null ? null : subAssembly.getName(),
                part.getDescription(),
                part.getFilePath(),
                workflow == null ? null : workflow.getQuotationStatus(),
                workflow == null ? null : workflow.getQuotationNumber(),
                workflow == null ? null : workflow.getQuotationRequestedDate(),
                workflow == null ? null : workflow.getQuotationReceivedDate(),
                workflow == null ? null : workflow.getQuotationPrice(),
                workflow == null ? null : workflow.getNegotiationPrice(),
                workflow == null ? null : workflow.getFinalPrice(),
                workflow == null ? "INR" : workflow.getCurrencyCode(),
                workflow == null ? null : workflow.getPurchaseOrderStatus(),
                workflow == null ? null : workflow.getPurchaseOrderReleasedDate(),
                workflow == null ? null : workflow.getLeadTimeDays(),
                workflow == null ? null : workflow.getPartReceivingDate(),
                workflow == null ? null : workflow.getPartReceivedStatus(),
                workflow == null ? null : workflow.getStoreInwardNumber(),
                workflow == null ? null : workflow.getQualityStatus());
    }

    private ElectricalStockComponentResponse stockResponse(ElectricalPart part, ElectricalStockItem stockItem) {
        ElectricalAssembly assembly = part.getAssembly();
        ElectricalAssembly mainAssembly = assembly.getParentAssembly() == null
                ? assembly : assembly.getParentAssembly();
        ElectricalAssembly subAssembly = assembly.getParentAssembly() == null ? null : assembly;
        return new ElectricalStockComponentResponse(
                part.getId(),
                stockItem == null ? null : stockItem.getId(),
                part.getPartNumber(),
                part.getPartName(),
                part.getQuantity(),
                mainAssembly.getAssemblyNumber(),
                subAssembly == null ? null : subAssembly.getAssemblyNumber(),
                part.getDescription(),
                part.getFilePath(),
                stockItem == null ? null : stockItem.getTotalWeightKg(),
                stockItem == null ? AvailabilityStatus.PENDING_CONFIRMATION : stockItem.getAvailabilityStatus(),
                stockItem == null ? null : stockItem.getUnavailabilityReason(),
                stockItem == null ? null : stockItem.getConfirmedBy(),
                stockItem == null ? null : stockItem.getConfirmedAt(),
                stockItem == null ? null : stockItem.getVersion());
    }

    private ElectricalAssemblyComponentResponse assemblyResponse(
            ElectricalPart part, ElectricalAssemblyWorkflow workflow) {
        ElectricalProcurementWorkflow procurementWorkflow = part.getModeOfPurchase() == ElectricalModeOfPurchase.STOCK
                ? null
                : procurementRepository.findByElectricalPartIdAndWorkflowType(part.getId(), part.getModeOfPurchase())
                        .orElse(null);
        return assemblyResponse(part, workflow, procurementWorkflow);
    }

    private ElectricalAssemblyComponentResponse assemblyResponse(
            ElectricalPart part,
            ElectricalAssemblyWorkflow workflow,
            ElectricalProcurementWorkflow procurementWorkflow) {
        ElectricalAssembly assembly = part.getAssembly();
        ElectricalAssembly mainAssembly = assembly.getParentAssembly() == null
                ? assembly : assembly.getParentAssembly();
        ElectricalAssembly subAssembly = assembly.getParentAssembly() == null ? null : assembly;
        return new ElectricalAssemblyComponentResponse(
                part.getId(),
                mainAssembly.getId(),
                mainAssembly.getAssemblyNumber(),
                mainAssembly.getName(),
                subAssembly == null ? null : subAssembly.getId(),
                subAssembly == null ? null : subAssembly.getAssemblyNumber(),
                subAssembly == null ? null : subAssembly.getName(),
                part.getPartNumber(),
                part.getPartName(),
                part.getFilePath(),
                part.getQuantity(),
                part.getModeOfPurchase(),
                procurementWorkflow == null ? null : procurementWorkflow.getPartReceivingDate(),
                workflow == null ? null : workflow.getAssemblyStartDate(),
                workflow == null ? null : workflow.getAssemblyCompleteDate(),
                workflow == null ? AssemblyStatus.NOT_STARTED : workflow.getAssemblyStatus());
    }

    private ElectricalPart requireReadyPart(
            Long projectId, Long electricalPartId, ElectricalModeOfPurchase mode) {
        requireProject(projectId);
        ElectricalPart part = partRepository.findByIdAndAssemblyProjectId(electricalPartId, projectId)
                .orElseThrow(() -> new ElectricalResourceNotFoundException("Electrical part", electricalPartId));
        ElectricalPartStatus requiredStatus = mode == ElectricalModeOfPurchase.STOCK
                ? STOCK_READY_STATUS
                : READY_STATUS;
        if (part.getModeOfPurchase() != mode || part.getPartStatus() != requiredStatus) {
            throw new IllegalArgumentException("Only electrical parts ready for " + mode.name().toLowerCase()
                    + " can be updated in this workspace.");
        }
        return part;
    }

    private static void validateStockDecision(
            ElectricalPart part, ElectricalStockItem stockItem, ProjectStockUpdateRequest request) {
        if (stockItem.getId() != null && !Objects.equals(request.version(), stockItem.getVersion())) {
            throw new OptimisticLockException(
                    "Stock confirmation changed. Reload the page before saving again.");
        }
        if (stockItem.getRequiredQuantity() != null
                && stockItem.getRequiredQuantity().compareTo(part.getQuantity()) != 0) {
            throw new IllegalArgumentException(
                    "The required quantity changed. Reload the electrical design register and reconfirm stock.");
        }
        if (!request.available()
                && (request.unavailabilityReason() == null || request.unavailabilityReason().isBlank())) {
            throw new IllegalArgumentException(
                    "Add a reason when the required quantity is unavailable.");
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private ElectricalPart requireAssemblyEligiblePart(Long projectId, Long electricalPartId) {
        requireProject(projectId);
        return partRepository.findReadyForAssembly(
                        projectId,
                        electricalPartId,
                        READY_STATUS,
                        ElectricalModeOfPurchase.PURCHASE,
                        PartReceivedStatus.RECEIVED,
                        QualityStatus.OK,
                        ElectricalModeOfPurchase.MANUFACTURE,
                        ElectricalModeOfPurchase.STOCK,
                        AvailabilityStatus.AVAILABLE,
                        STOCK_READY_STATUS)
                .orElseThrow(() -> new ElectricalResourceNotFoundException(
                        "Eligible electrical assembly component", electricalPartId));
    }

    private List<ElectricalPart> eligibleAssemblyParts(Long projectId) {
        return partRepository.findReadyForAssembly(
                projectId,
                READY_STATUS,
                ElectricalModeOfPurchase.PURCHASE,
                PartReceivedStatus.RECEIVED,
                QualityStatus.OK,
                ElectricalModeOfPurchase.MANUFACTURE,
                ElectricalModeOfPurchase.STOCK,
                AvailabilityStatus.AVAILABLE,
                STOCK_READY_STATUS);
    }

    private List<Long> partIds(Collection<ElectricalPart> parts) {
        return parts.stream().map(ElectricalPart::getId).toList();
    }

    private void requireProject(Long projectId) {
        projectRepository.findById(projectId).orElseThrow(() -> new ProjectNotFoundException(projectId));
    }
}
