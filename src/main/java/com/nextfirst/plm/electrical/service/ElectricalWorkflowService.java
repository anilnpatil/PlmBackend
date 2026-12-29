package com.nextfirst.plm.electrical.service;

import java.time.LocalDate;
import java.time.Instant;
import java.util.ArrayList;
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
import com.nextfirst.plm.sourcing.entity.PurchaseOrderDiscipline;
import com.nextfirst.plm.sourcing.entity.StoreStatus;
import com.nextfirst.plm.sourcing.repository.PurchaseOrderDocumentLineRepository;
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
    private final PurchaseOrderDocumentLineRepository purchaseOrderLineRepository;

    public ElectricalWorkflowService(
            ElectricalPartRepository partRepository,
            ElectricalProcurementWorkflowRepository procurementRepository,
            ElectricalStockItemRepository stockRepository,
            ElectricalAssemblyWorkflowRepository assemblyWorkflowRepository,
            ProjectRepository projectRepository,
            AuthAuditService auditService,
            SupplierSelectionResolver supplierSelectionResolver,
            PurchaseOrderDocumentLineRepository purchaseOrderLineRepository) {
        this.partRepository = partRepository;
        this.procurementRepository = procurementRepository;
        this.stockRepository = stockRepository;
        this.assemblyWorkflowRepository = assemblyWorkflowRepository;
        this.projectRepository = projectRepository;
        this.auditService = auditService;
        this.supplierSelectionResolver = supplierSelectionResolver;
        this.purchaseOrderLineRepository = purchaseOrderLineRepository;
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

    @Transactional
    @PreAuthorize("@authorizationService.hasProjectPermission(authentication, #p0, 'PURCHASE_COMPONENTS_UPDATE', 'ELECTRICAL_PURCHASE')")
    public ElectricalProcurementComponentResponse requestPurchaseStoreCheck(
            @P("projectId") Long projectId,
            Long electricalPartId,
            Authentication authentication) {
        requireProject(projectId);
        ElectricalPart part = partRepository.findForUpdate(electricalPartId, projectId)
                .orElseThrow(() -> new ElectricalResourceNotFoundException("Electrical part", electricalPartId));
        if (part.getModeOfPurchase() != ElectricalModeOfPurchase.PURCHASE
                || part.getPartStatus() != READY_STATUS) {
            throw new IllegalArgumentException(
                    "Only electrical parts ready for purchase can be sent for a store check.");
        }
        if (purchaseOrderLineRepository.existsByComponentTypeAndComponentId(
                PurchaseOrderDiscipline.ELECTRICAL.name(), electricalPartId)) {
            throw new IllegalArgumentException(
                    "Remove this part from its saved purchase order before requesting a store check.");
        }
        ElectricalProcurementWorkflow workflow = procurementRepository
                .findByElectricalPartIdAndWorkflowType(electricalPartId, ElectricalModeOfPurchase.PURCHASE)
                .orElse(null);
        if (workflow != null && workflow.getPurchaseOrderStatus() == PurchaseOrderStatus.RELEASED) {
            throw new IllegalArgumentException("A part on a released purchase order cannot be sent for a store check.");
        }

        ElectricalStockItem stockItem = stockRepository.findByElectricalPartId(electricalPartId)
                .orElseGet(ElectricalStockItem::new);
        boolean created = stockItem.getId() == null;
        if (created || stockItem.getAvailabilityStatus() != AvailabilityStatus.PENDING_CONFIRMATION) {
            stockItem.setElectricalPart(part);
            stockItem.setRequiredQuantity(part.getQuantity());
            stockItem.setAvailabilityStatus(AvailabilityStatus.PENDING_CONFIRMATION);
            stockItem.setUnavailabilityReason(null);
            stockItem.setConfirmedBy(null);
            stockItem.setConfirmedAt(null);
            stockItem = stockRepository.save(stockItem);
            auditService.record("ELECTRICAL_PURCHASE_STORE_CHECK_REQUESTED", "ELECTRICAL_STOCK_ITEM",
                    stockItem.getId(), part.getPartNumber());
        }
        return procurementResponse(part, workflow, stockItem);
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
        List<ElectricalPart> parts = new ArrayList<>(partRepository.findReadyForMode(
                projectId, ElectricalModeOfPurchase.STOCK, STOCK_READY_STATUS));
        List<ElectricalPart> purchaseCandidates = partRepository.findReadyForMode(
                projectId, ElectricalModeOfPurchase.PURCHASE, READY_STATUS);
        Map<Long, ElectricalStockItem> purchaseStockItems = purchaseCandidates.isEmpty()
                ? Map.of()
                : stockRepository.findByElectricalPartIdIn(partIds(purchaseCandidates)).stream()
                        .collect(Collectors.toMap(
                                item -> item.getElectricalPart().getId(), Function.identity()));
        purchaseCandidates.stream()
                .filter(part -> purchaseStockItems.containsKey(part.getId())
                        && purchaseStockItems.get(part.getId()).getAvailabilityStatus()
                                == AvailabilityStatus.PENDING_CONFIRMATION)
                .forEach(parts::add);
        parts.sort(java.util.Comparator.comparing(ElectricalPart::getPartNumber));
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
        ElectricalPart part = requireStockDecisionPart(projectId, electricalPartId);
        ElectricalStockItem stockItem = stockRepository.findByElectricalPartId(electricalPartId)
                .orElseGet(ElectricalStockItem::new);
        boolean created = stockItem.getId() == null;
        validateStockDecision(part, stockItem, request);
        boolean storeCheck = part.getModeOfPurchase() == ElectricalModeOfPurchase.PURCHASE;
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
            if (!storeCheck) {
                ElectricalPartStatus previousStatus = part.getPartStatus();
                part.setModeOfPurchase(ElectricalModeOfPurchase.PURCHASE);
                part.setPartStatus(READY_STATUS);
                part.setCompletedDate(LocalDate.now());
                partRepository.save(part);
                auditService.record("ELECTRICAL_PART_RETURNED_TO_PURCHASE", "ELECTRICAL_PART",
                        part.getId(), part.getPartNumber() + ": " + previousStatus
                                + " -> " + READY_STATUS);
            }
        } else if (storeCheck) {
            part.setModeOfPurchase(ElectricalModeOfPurchase.STOCK);
            part.setPartStatus(STOCK_READY_STATUS);
            partRepository.save(part);
            auditService.record("ELECTRICAL_PURCHASE_PART_AVAILABLE_FROM_STORE",
                    "ELECTRICAL_PART", part.getId(), part.getPartNumber());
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
        List<ElectricalPart> parts = new ArrayList<>(
                partRepository.findReadyForMode(projectId, mode, READY_STATUS));
        if (mode == ElectricalModeOfPurchase.PURCHASE) {
            List<ElectricalPart> availableStockParts = partRepository.findReadyForMode(
                    projectId, ElectricalModeOfPurchase.STOCK, STOCK_READY_STATUS);
            Map<Long, ElectricalStockItem> availableStockItems = availableStockParts.isEmpty()
                    ? Map.of()
                    : stockRepository.findByElectricalPartIdIn(partIds(availableStockParts)).stream()
                            .collect(Collectors.toMap(
                                    item -> item.getElectricalPart().getId(), Function.identity()));
            availableStockParts.stream()
                    .filter(part -> availableStockItems.containsKey(part.getId())
                            && availableStockItems.get(part.getId()).getAvailabilityStatus()
                                    == AvailabilityStatus.AVAILABLE)
                    .forEach(parts::add);
            parts.sort(java.util.Comparator.comparing(ElectricalPart::getPartNumber));
        }
        return procurementComponents(parts, mode);
    }

    private List<ElectricalProcurementComponentResponse> procurementComponents(
            List<ElectricalPart> parts, ElectricalModeOfPurchase mode) {
        Map<Long, ElectricalProcurementWorkflow> workflows = parts.isEmpty()
                ? Map.of()
                : procurementRepository.findByElectricalPartIdInAndWorkflowType(partIds(parts), mode).stream()
                        .collect(Collectors.toMap(
                                workflow -> workflow.getElectricalPart().getId(), Function.identity()));
        Map<Long, ElectricalStockItem> stockItems = parts.isEmpty()
                ? Map.of()
                : stockRepository.findByElectricalPartIdIn(partIds(parts)).stream()
                        .collect(Collectors.toMap(
                                item -> item.getElectricalPart().getId(), Function.identity()));
        return parts.stream()
                .map(part -> procurementResponse(
                        part, workflows.get(part.getId()), stockItems.get(part.getId())))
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
        ElectricalStockItem pendingStockItem = mode == ElectricalModeOfPurchase.PURCHASE
                ? stockRepository.findByElectricalPartId(electricalPartId).orElse(null)
                : null;
        if (request.purchaseOrderStatus() == PurchaseOrderStatus.RELEASED
                && pendingStockItem != null
                && pendingStockItem.getAvailabilityStatus() == AvailabilityStatus.PENDING_CONFIRMATION) {
            throw new IllegalArgumentException(
                    "Complete or cancel the pending store check before releasing a purchase order.");
        }
        if (request.purchaseOrderStatus() == PurchaseOrderStatus.RELEASED
                && pendingStockItem != null
                && pendingStockItem.getAvailabilityStatus() == AvailabilityStatus.AVAILABLE) {
            throw new IllegalArgumentException(
                    "This part is already available in store and cannot be released on a purchase order.");
        }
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
        return procurementResponse(part, workflow, pendingStockItem);
    }

    private ElectricalProcurementComponentResponse procurementResponse(
            ElectricalPart part, ElectricalProcurementWorkflow workflow, ElectricalStockItem stockItem) {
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
                workflow == null ? null : workflow.getQualityStatus(),
                storeStatus(stockItem),
                stockItem == null ? null : stockItem.getUnavailabilityReason());
    }

    private static StoreStatus storeStatus(ElectricalStockItem stockItem) {
        if (stockItem == null) {
            return StoreStatus.NOT_CHECKED;
        }
        return switch (stockItem.getAvailabilityStatus()) {
            case PENDING_CONFIRMATION -> StoreStatus.PENDING;
            case AVAILABLE -> StoreStatus.AVAILABLE;
            case UNAVAILABLE -> StoreStatus.NOT_AVAILABLE;
        };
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
                stockItem == null ? null : stockItem.getVersion(),
                part.getModeOfPurchase() == ElectricalModeOfPurchase.PURCHASE);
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
        ElectricalPart part = partRepository.findForUpdate(electricalPartId, projectId)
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

    private ElectricalPart requireStockDecisionPart(Long projectId, Long electricalPartId) {
        requireProject(projectId);
        ElectricalPart part = partRepository.findForUpdate(electricalPartId, projectId)
                .orElseThrow(() -> new ElectricalResourceNotFoundException("Electrical part", electricalPartId));
        boolean stockPart = part.getModeOfPurchase() == ElectricalModeOfPurchase.STOCK
                && part.getPartStatus() == STOCK_READY_STATUS;
        boolean pendingPurchaseCheck = part.getModeOfPurchase() == ElectricalModeOfPurchase.PURCHASE
                && part.getPartStatus() == READY_STATUS
                && stockRepository.findByElectricalPartId(electricalPartId)
                        .map(item -> item.getAvailabilityStatus() == AvailabilityStatus.PENDING_CONFIRMATION)
                        .orElse(false);
        if (!stockPart && !pendingPurchaseCheck) {
            throw new IllegalArgumentException(
                    "Only electrical stock parts and pending purchase store checks can be updated here.");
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
