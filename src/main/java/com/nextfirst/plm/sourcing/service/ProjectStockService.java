package com.nextfirst.plm.sourcing.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import jakarta.persistence.OptimisticLockException;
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
import com.nextfirst.plm.sourcing.dto.ProjectStockComponentResponse;
import com.nextfirst.plm.sourcing.dto.ProjectStockUpdateRequest;
import com.nextfirst.plm.sourcing.entity.AvailabilityStatus;
import com.nextfirst.plm.sourcing.entity.ProjectStockItem;
import com.nextfirst.plm.sourcing.repository.ProjectStockItemRepository;

@Service
public class ProjectStockService {
    private final DesignPartsRepository designPartsRepository;
    private final ProjectStockItemRepository stockRepository;
    private final ProjectRepository projectRepository;
    private final AuthAuditService auditService;

    public ProjectStockService(
            DesignPartsRepository designPartsRepository,
            ProjectStockItemRepository stockRepository,
            ProjectRepository projectRepository,
            AuthAuditService auditService) {
        this.designPartsRepository = designPartsRepository;
        this.stockRepository = stockRepository;
        this.projectRepository = projectRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("@authorizationService.hasProjectPermission(authentication, #p0, 'PROJECT_STOCK_READ', 'STOCK')")
    public List<ProjectStockComponentResponse> components(
            @P("projectId") Long projectId, Authentication authentication) {
        requireProject(projectId);
        List<DesignParts> parts = new ArrayList<>(eligibleParts(projectId));
        List<DesignParts> purchaseCandidates = designPartsRepository.findReadyForMode(
                projectId, ModeOfPurchase.PURCHASE, PartStatus.READY_TO_PURCHASE, true);
        Map<Long, ProjectStockItem> purchaseStockItems = stockRepository.findByDesignPartIdIn(
                        purchaseCandidates.stream().map(DesignParts::getId).toList())
                .stream().collect(Collectors.toMap(
                        item -> item.getDesignPart().getId(), Function.identity()));
        purchaseCandidates.stream()
                .filter(part -> purchaseStockItems.containsKey(part.getId())
                        && purchaseStockItems.get(part.getId()).getAvailabilityStatus()
                                == AvailabilityStatus.PENDING_CONFIRMATION)
                .forEach(parts::add);
        parts.sort(java.util.Comparator.comparing(DesignParts::getPartNumber));
        Map<Long, ProjectStockItem> stockItems = stockRepository.findByDesignPartIdIn(
                        parts.stream().map(DesignParts::getId).toList())
                .stream().collect(Collectors.toMap(
                        item -> item.getDesignPart().getId(), Function.identity()));
        return parts.stream().map(part -> toResponse(part, stockItems.get(part.getId()))).toList();
    }

    @Transactional
    @PreAuthorize("@authorizationService.hasProjectPermission(authentication, #p0, 'PROJECT_STOCK_UPDATE', 'STOCK')")
    public ProjectStockComponentResponse update(
            @P("projectId") Long projectId,
            Long designPartId,
            ProjectStockUpdateRequest request,
            Authentication authentication) {
        DesignParts part = requireEligiblePart(projectId, designPartId);
        ProjectStockItem stockItem = stockRepository.findByDesignPartId(designPartId)
                .orElseGet(ProjectStockItem::new);
        boolean created = stockItem.getId() == null;
        validateDecision(part, stockItem, request);
        boolean storeCheck = part.getModeOfPurchase() == ModeOfPurchase.PURCHASE;
        stockItem.setDesignPart(part);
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
        auditService.record(created ? "PROJECT_STOCK_ITEM_CREATED" : "PROJECT_STOCK_ITEM_UPDATED",
                "PROJECT_STOCK_ITEM", stockItem.getId(),
                part.getPartNumber() + ": " + stockItem.getAvailabilityStatus());
        if (unavailable) {
            if (!storeCheck) {
                PartStatus previousStatus = part.getPartStatus();
                part.setModeOfPurchase(ModeOfPurchase.PURCHASE);
                part.setPartStatus(PartStatus.READY_TO_PURCHASE);
                part.setCompletedDate(LocalDate.now());
                designPartsRepository.save(part);
                auditService.record("DESIGN_PART_RETURNED_TO_PURCHASE", "DESIGN_PART",
                        part.getId(), part.getPartNumber() + ": " + previousStatus
                                + " -> " + PartStatus.READY_TO_PURCHASE);
            }
        } else if (storeCheck) {
            part.setModeOfPurchase(ModeOfPurchase.STOCK);
            part.setPartStatus(PartStatus.AVAILABLE_IN_STOCK);
            designPartsRepository.save(part);
            auditService.record("PURCHASE_PART_AVAILABLE_FROM_STORE", "DESIGN_PART",
                    part.getId(), part.getPartNumber());
        }
        return toResponse(part, stockItem);
    }

    private List<DesignParts> eligibleParts(Long projectId) {
        return designPartsRepository.findReadyForMode(
                projectId, ModeOfPurchase.STOCK, PartStatus.AVAILABLE_IN_STOCK, false);
    }

    private DesignParts requireEligiblePart(Long projectId, Long designPartId) {
        requireProject(projectId);
        DesignParts part = designPartsRepository.findForUpdate(designPartId, projectId)
                .orElseThrow(() -> new DesignResourceNotFoundException("Part", designPartId));
        boolean stockPart = part.getModeOfPurchase() == ModeOfPurchase.STOCK
                && part.getPartStatus() == PartStatus.AVAILABLE_IN_STOCK;
        boolean pendingPurchaseCheck = part.getModeOfPurchase() == ModeOfPurchase.PURCHASE
                && part.getPartStatus() == PartStatus.READY_TO_PURCHASE
                && stockRepository.findByDesignPartId(designPartId)
                        .map(item -> item.getAvailabilityStatus() == AvailabilityStatus.PENDING_CONFIRMATION)
                        .orElse(false);
        if (!stockPart && !pendingPurchaseCheck) {
            throw new IllegalArgumentException(
                    "Only project stock parts and pending purchase store checks can be updated here");
        }
        return part;
    }

    private static void validateDecision(
            DesignParts part, ProjectStockItem stockItem, ProjectStockUpdateRequest request) {
        if (stockItem.getId() != null && !Objects.equals(request.version(), stockItem.getVersion())) {
            throw new OptimisticLockException(
                    "Stock confirmation changed. Reload the page before saving again.");
        }
        if (stockItem.getRequiredQuantity() != null
                && stockItem.getRequiredQuantity().compareTo(part.getQuantity()) != 0) {
            throw new IllegalArgumentException(
                    "The required quantity changed. Reload the design register and reconfirm stock.");
        }
        if (!request.available()
                && (request.unavailabilityReason() == null || request.unavailabilityReason().isBlank())) {
            throw new IllegalArgumentException(
                    "Add a reason when the required quantity is unavailable.");
        }
    }

    private ProjectStockComponentResponse toResponse(DesignParts part, ProjectStockItem stockItem) {
        return new ProjectStockComponentResponse(
                part.getId(),
                stockItem == null ? null : stockItem.getId(),
                part.getPartNumber(),
                part.getPartName(),
                part.getQuantity(),
                part.getMainAssembly().getAssemblyNumber(),
                part.getSubAssembly() == null ? null : part.getSubAssembly().getAssemblyNumber(),
                part.getDescription(),
                part.getFilePath(),
                stockItem == null ? null : stockItem.getTotalWeightKg(),
                stockItem == null ? AvailabilityStatus.PENDING_CONFIRMATION : stockItem.getAvailabilityStatus(),
                stockItem == null ? null : stockItem.getUnavailabilityReason(),
                stockItem == null ? null : stockItem.getConfirmedBy(),
                stockItem == null ? null : stockItem.getConfirmedAt(),
                stockItem == null ? null : stockItem.getVersion(),
                part.getModeOfPurchase() == ModeOfPurchase.PURCHASE);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private void requireProject(Long projectId) {
        projectRepository.findById(projectId).orElseThrow(() -> new ProjectNotFoundException(projectId));
    }
}
