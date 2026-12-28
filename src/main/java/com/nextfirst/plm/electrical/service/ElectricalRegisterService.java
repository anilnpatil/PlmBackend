package com.nextfirst.plm.electrical.service;

import java.time.LocalDate;
import java.math.BigDecimal;
import java.util.List;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.parameters.P;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nextfirst.plm.auth.service.AuthAuditService;
import com.nextfirst.plm.auth.service.AuthorizationService;
import com.nextfirst.plm.electrical.dto.ElectricalAssemblyRequest;
import com.nextfirst.plm.electrical.dto.ElectricalAssemblyResponse;
import com.nextfirst.plm.electrical.dto.ElectricalPartRequest;
import com.nextfirst.plm.electrical.dto.ElectricalPartResponse;
import com.nextfirst.plm.electrical.dto.ElectricalSubAssemblyResponse;
import com.nextfirst.plm.electrical.dto.ElectricalWorkspaceResponse;
import com.nextfirst.plm.electrical.entity.ElectricalAssembly;
import com.nextfirst.plm.electrical.entity.ElectricalModeOfPurchase;
import com.nextfirst.plm.electrical.entity.ElectricalPart;
import com.nextfirst.plm.electrical.entity.ElectricalPartStatus;
import com.nextfirst.plm.electrical.entity.ElectricalStockItem;
import com.nextfirst.plm.electrical.exception.ElectricalResourceNotFoundException;
import com.nextfirst.plm.electrical.repository.ElectricalAssemblyRepository;
import com.nextfirst.plm.electrical.repository.ElectricalPartRepository;
import com.nextfirst.plm.electrical.repository.ElectricalStockItemRepository;
import com.nextfirst.plm.project.entity.Projects;
import com.nextfirst.plm.project.exception.ProjectNotFoundException;
import com.nextfirst.plm.project.repository.ProjectRepository;
import com.nextfirst.plm.sourcing.entity.AvailabilityStatus;

@Service
public class ElectricalRegisterService {
    private static final String ELECTRICAL_AREA = "ELECTRICAL_DESIGN";

    private final ElectricalAssemblyRepository assemblyRepository;
    private final ElectricalPartRepository partRepository;
    private final ProjectRepository projectRepository;
    private final AuthorizationService authorizationService;
    private final AuthAuditService auditService;
    private final ElectricalStockItemRepository stockRepository;

    public ElectricalRegisterService(
            ElectricalAssemblyRepository assemblyRepository,
            ElectricalPartRepository partRepository,
            ProjectRepository projectRepository,
            AuthorizationService authorizationService,
            AuthAuditService auditService,
            ElectricalStockItemRepository stockRepository) {
        this.assemblyRepository = assemblyRepository;
        this.partRepository = partRepository;
        this.projectRepository = projectRepository;
        this.authorizationService = authorizationService;
        this.auditService = auditService;
        this.stockRepository = stockRepository;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("@authorizationService.hasProjectPermission(authentication, #p0, 'ELECTRICAL_READ', 'ELECTRICAL_DESIGN') or "
            + "@authorizationService.hasProjectPermission(authentication, #p0, 'ELECTRICAL_UPDATE', 'ELECTRICAL_DESIGN')")
    public ElectricalWorkspaceResponse workspace(@P("projectId") Long projectId, Authentication authentication) {
        requireProject(projectId);
        List<ElectricalAssemblyResponse> assemblies = assemblyRepository
                .findByProjectIdAndParentAssemblyIsNullOrderById(projectId)
                .stream().map(this::assemblyResponse).toList();
        return new ElectricalWorkspaceResponse(assemblies,
                authorizationService.hasProjectPermission(
                        authentication, projectId, "ELECTRICAL_UPDATE", ELECTRICAL_AREA));
    }

    @Transactional
    @PreAuthorize("@authorizationService.hasProjectPermission(authentication, #p0, 'ELECTRICAL_UPDATE', 'ELECTRICAL_DESIGN')")
    public void createAssembly(
            @P("projectId") Long projectId,
            ElectricalAssemblyRequest request,
            Authentication authentication) {
        Projects project = requireProject(projectId);
        ElectricalAssembly parent = request.parentAssemblyId() == null
                ? null
                : requireAssembly(projectId, request.parentAssemblyId());
        if (parent != null && parent.getParentAssembly() != null) {
            throw new IllegalArgumentException("Electrical assemblies support only main and subassembly levels");
        }
        String number = request.assemblyNumber().trim();
        if (duplicateAssemblyNumber(projectId, parent, number)) {
            throw new IllegalArgumentException("An electrical assembly with this number already exists at this level");
        }

        ElectricalAssembly assembly = new ElectricalAssembly();
        assembly.setProject(project);
        assembly.setParentAssembly(parent);
        assembly.setAssemblyNumber(number);
        assembly.setName(request.name().trim());
        assembly.setDescription(blankToNull(request.description()));
        assembly.setCreatedBy(authentication.getName());
        assembly = assemblyRepository.save(assembly);
        auditService.record("ELECTRICAL_ASSEMBLY_CREATED", "ELECTRICAL_ASSEMBLY",
                assembly.getId(), assembly.getAssemblyNumber());
    }

    @Transactional
    @PreAuthorize("@authorizationService.hasProjectPermission(authentication, #p0, 'ELECTRICAL_UPDATE', 'ELECTRICAL_DESIGN')")
    public void updateAssembly(
            @P("projectId") Long projectId,
            Long assemblyId,
            ElectricalAssemblyRequest request) {
        ElectricalAssembly assembly = requireAssembly(projectId, assemblyId);
        Long currentParentId = assembly.getParentAssembly() == null
                ? null : assembly.getParentAssembly().getId();
        if (!java.util.Objects.equals(currentParentId, request.parentAssemblyId())) {
            throw new IllegalArgumentException("An electrical assembly cannot be moved to another hierarchy level");
        }
        String number = request.assemblyNumber().trim();
        if (!assembly.getAssemblyNumber().equalsIgnoreCase(number)
                && duplicateAssemblyNumber(projectId, assembly.getParentAssembly(), number)) {
            throw new IllegalArgumentException("An electrical assembly with this number already exists at this level");
        }
        assembly.setAssemblyNumber(number);
        assembly.setName(request.name().trim());
        assembly.setDescription(blankToNull(request.description()));
        assembly = assemblyRepository.save(assembly);
        auditService.record("ELECTRICAL_ASSEMBLY_UPDATED", "ELECTRICAL_ASSEMBLY",
                assembly.getId(), assembly.getAssemblyNumber());
    }

    @Transactional
    @PreAuthorize("@authorizationService.hasProjectPermission(authentication, #p0, 'ELECTRICAL_UPDATE', 'ELECTRICAL_DESIGN')")
    public void deleteAssembly(
            @P("projectId") Long projectId, Long assemblyId, Authentication authentication) {
        ElectricalAssembly assembly = requireAssembly(projectId, assemblyId);
        if (hasReadyPartsInAssembly(assemblyId) && !authorizationService.isSystemAdmin(authentication)) {
            throw new AccessDeniedException("Only an administrator can delete assemblies containing ready parts");
        }
        auditService.record("ELECTRICAL_ASSEMBLY_DELETED", "ELECTRICAL_ASSEMBLY",
                assembly.getId(), assembly.getAssemblyNumber());
        assemblyRepository.delete(assembly);
    }

    @Transactional
    @PreAuthorize("@authorizationService.hasProjectPermission(authentication, #p0, 'ELECTRICAL_UPDATE', 'ELECTRICAL_DESIGN')")
    public ElectricalPartResponse createPart(
            @P("projectId") Long projectId,
            ElectricalPartRequest request,
            Authentication authentication) {
        ElectricalAssembly assembly = requireAssembly(projectId, request.assemblyId());
        String number = request.partNumber().trim();
        if (partRepository.existsByAssemblyIdAndPartNumberIgnoreCase(assembly.getId(), number)) {
            throw new IllegalArgumentException("An electrical part with this number already exists in the assembly");
        }
        ElectricalPart part = new ElectricalPart();
        part.setAssembly(assembly);
        part.setPartNumber(number);
        part.setPartName(request.partName().trim());
        part.setQuantity(request.quantity());
        part.setDescription(blankToNull(request.description()));
        applyPartWorkflowFields(part, request);
        part.setCreatedBy(authentication.getName());
        part = partRepository.save(part);
        auditService.record("ELECTRICAL_PART_CREATED", "ELECTRICAL_PART", part.getId(), part.getPartNumber());
        return partResponse(part);
    }

    private void updateStockAllocationForDesignChange(
            ElectricalPart part, ElectricalModeOfPurchase nextMode, BigDecimal nextQuantity) {
        ElectricalStockItem stockItem = stockRepository.findByElectricalPartId(part.getId()).orElse(null);
        if (nextMode == ElectricalModeOfPurchase.STOCK) {
            if (stockItem != null && (stockItem.getRequiredQuantity() == null
                    || stockItem.getRequiredQuantity().compareTo(nextQuantity) != 0
                    || part.getModeOfPurchase() != ElectricalModeOfPurchase.STOCK
                            && stockItem.getAvailabilityStatus() != AvailabilityStatus.PENDING_CONFIRMATION)) {
                stockItem.setRequiredQuantity(nextQuantity);
                stockItem.setAvailabilityStatus(AvailabilityStatus.PENDING_CONFIRMATION);
                stockItem.setUnavailabilityReason(null);
                stockItem.setConfirmedBy(null);
                stockItem.setConfirmedAt(null);
                stockRepository.save(stockItem);
                auditService.record("PROJECT_STOCK_CONFIRMATION_RESET", "ELECTRICAL_STOCK_ITEM",
                        stockItem.getId(), part.getPartNumber() + ": required quantity changed");
            }
            return;
        }

        if (stockItem == null) {
            return;
        }
        if (part.getModeOfPurchase() == ElectricalModeOfPurchase.STOCK) {
            if (stockItem.getAvailabilityStatus() == AvailabilityStatus.AVAILABLE) {
                throw new IllegalArgumentException(
                        "The full quantity is available in Project Stock. Keep the Stock source or update its confirmation first.");
            }
        }
        if (nextMode == ElectricalModeOfPurchase.PURCHASE
                && stockItem.getAvailabilityStatus() != AvailabilityStatus.AVAILABLE
                && (stockItem.getRequiredQuantity() == null
                        || stockItem.getRequiredQuantity().compareTo(nextQuantity) != 0)) {
            stockItem.setRequiredQuantity(nextQuantity);
            stockItem.setAvailabilityStatus(AvailabilityStatus.PENDING_CONFIRMATION);
            stockItem.setUnavailabilityReason(null);
            stockItem.setConfirmedBy(null);
            stockItem.setConfirmedAt(null);
            stockRepository.save(stockItem);
            auditService.record("ELECTRICAL_STOCK_CONFIRMATION_RESET", "ELECTRICAL_STOCK_ITEM",
                    stockItem.getId(), part.getPartNumber() + ": required quantity changed");
        }
    }

    @Transactional
    @PreAuthorize("@authorizationService.hasProjectPermission(authentication, #p0, 'ELECTRICAL_UPDATE', 'ELECTRICAL_DESIGN')")
    public ElectricalPartResponse updatePart(
            @P("projectId") Long projectId,
            Long partId,
            ElectricalPartRequest request,
            Authentication authentication) {
        ElectricalPart part = partRepository.findByIdAndAssemblyProjectId(partId, projectId)
                .orElseThrow(() -> new ElectricalResourceNotFoundException("Electrical part", partId));
        requireMatchingVersion(part, request.version());
        if (request.modeOfPurchase() != ElectricalModeOfPurchase.STOCK) {
            requireAdminForReadyPart(part, authentication);
        }
        ElectricalAssembly assembly = requireAssembly(projectId, request.assemblyId());
        String number = request.partNumber().trim();
        if ((!part.getAssembly().getId().equals(assembly.getId())
                || !part.getPartNumber().equalsIgnoreCase(number))
                && partRepository.existsByAssemblyIdAndPartNumberIgnoreCase(assembly.getId(), number)) {
            throw new IllegalArgumentException("An electrical part with this number already exists in the assembly");
        }
        part.setAssembly(assembly);
        part.setPartNumber(number);
        part.setPartName(request.partName().trim());
        updateStockAllocationForDesignChange(part, request.modeOfPurchase(), request.quantity());
        part.setQuantity(request.quantity());
        part.setDescription(blankToNull(request.description()));
        applyPartWorkflowFields(part, request);
        part = partRepository.save(part);
        auditService.record("ELECTRICAL_PART_UPDATED", "ELECTRICAL_PART", part.getId(), part.getPartNumber());
        return partResponse(part);
    }

    @Transactional
    @PreAuthorize("@authorizationService.hasProjectPermission(authentication, #p0, 'ELECTRICAL_UPDATE', 'ELECTRICAL_DESIGN')")
    public void deletePart(
            @P("projectId") Long projectId, Long partId, Authentication authentication) {
        ElectricalPart part = partRepository.findByIdAndAssemblyProjectId(partId, projectId)
                .orElseThrow(() -> new ElectricalResourceNotFoundException("Electrical part", partId));
        requireAdminForReadyPart(part, authentication);
        auditService.record("ELECTRICAL_PART_DELETED", "ELECTRICAL_PART", part.getId(), part.getPartNumber());
        partRepository.delete(part);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("@authorizationService.hasProjectPermission(authentication, #p0, 'ELECTRICAL_READ', 'ELECTRICAL_DESIGN') or "
            + "@authorizationService.hasProjectPermission(authentication, #p0, 'ELECTRICAL_UPDATE', 'ELECTRICAL_DESIGN')")
    public String partFilePath(@P("projectId") Long projectId, Long partId) {
        ElectricalPart part = partRepository.findByIdAndAssemblyProjectId(partId, projectId)
                .orElseThrow(() -> new ElectricalResourceNotFoundException("Electrical part", partId));
        if (part.getFilePath() == null || part.getFilePath().isBlank()) {
            throw new ElectricalResourceNotFoundException("Electrical part file", partId);
        }
        return part.getFilePath();
    }

    private ElectricalAssemblyResponse assemblyResponse(ElectricalAssembly assembly) {
        List<ElectricalPartResponse> parts = partsFor(assembly.getId());
        List<ElectricalSubAssemblyResponse> subAssemblies = assemblyRepository
                .findByParentAssemblyIdOrderById(assembly.getId())
                .stream().map(this::subAssemblyResponse).toList();
        return new ElectricalAssemblyResponse(
                assembly.getId(), assembly.getProject().getId(), assembly.getAssemblyNumber(),
                assembly.getName(), assembly.getDescription(), assembly.getCreatedBy(),
                assembly.getCreatedAt(), parts, subAssemblies);
    }

    private ElectricalSubAssemblyResponse subAssemblyResponse(ElectricalAssembly assembly) {
        return new ElectricalSubAssemblyResponse(
                assembly.getId(), assembly.getParentAssembly().getId(), assembly.getAssemblyNumber(),
                assembly.getName(), assembly.getDescription(), assembly.getCreatedBy(),
                assembly.getCreatedAt(), partsFor(assembly.getId()));
    }

    private List<ElectricalPartResponse> partsFor(Long assemblyId) {
        return partRepository.findByAssemblyIdOrderByPartNumber(assemblyId)
                .stream().map(this::partResponse).toList();
    }

    private ElectricalPartResponse partResponse(ElectricalPart part) {
        return new ElectricalPartResponse(
                part.getId(), part.getAssembly().getId(), part.getPartNumber(), part.getPartName(),
                part.getQuantity(), part.getDescription(), part.getMake(), part.getModeOfPurchase(),
                part.getPartStatus(), part.getCreatedBy(), part.getFilePath(), part.getStartDate(),
                part.getCompletedDate(), part.getCreatedAt(), part.getVersion());
    }

    private ElectricalAssembly requireAssembly(Long projectId, Long assemblyId) {
        requireProject(projectId);
        return assemblyRepository.findByIdAndProjectId(assemblyId, projectId)
                .orElseThrow(() -> new ElectricalResourceNotFoundException("Electrical assembly", assemblyId));
    }

    private Projects requireProject(Long projectId) {
        return projectRepository.findById(projectId)
                .orElseThrow(() -> new ProjectNotFoundException(projectId));
    }

    private boolean duplicateAssemblyNumber(Long projectId, ElectricalAssembly parent, String number) {
        return parent == null
                ? assemblyRepository.existsByProjectIdAndParentAssemblyIsNullAndAssemblyNumberIgnoreCase(projectId, number)
                : assemblyRepository.existsByParentAssemblyIdAndAssemblyNumberIgnoreCase(parent.getId(), number);
    }

    private void requireAdminForReadyPart(ElectricalPart part, Authentication authentication) {
        if (part.getPartStatus() == ElectricalPartStatus.READY_TO_PURCHASE
                && !authorizationService.isSystemAdmin(authentication)) {
            throw new AccessDeniedException("Only an administrator can edit parts marked Ready to purchase");
        }
    }

    private boolean hasReadyPartsInAssembly(Long assemblyId) {
        boolean hasReadyParts = partRepository.findByAssemblyIdOrderByPartNumber(assemblyId).stream()
                .anyMatch(part -> part.getPartStatus() == ElectricalPartStatus.READY_TO_PURCHASE);
        if (hasReadyParts) {
            return true;
        }
        return assemblyRepository.findByParentAssemblyIdOrderById(assemblyId).stream()
                .flatMap(subAssembly -> partRepository.findByAssemblyIdOrderByPartNumber(subAssembly.getId()).stream())
                .anyMatch(part -> part.getPartStatus() == ElectricalPartStatus.READY_TO_PURCHASE);
    }

    private static void requireMatchingVersion(ElectricalPart part, Long requestedVersion) {
        if (requestedVersion != null && !requestedVersion.equals(part.getVersion())) {
            throw new jakarta.persistence.OptimisticLockException(
                    "This electrical part was updated by another user. Reload the page and try again.");
        }
    }

    private static ElectricalPartStatus normalizePartStatus(
            ElectricalModeOfPurchase mode, ElectricalPartStatus status) {
        if (mode == ElectricalModeOfPurchase.STOCK) {
            return ElectricalPartStatus.AVAILABLE_IN_STOCK;
        }
        return status == ElectricalPartStatus.AVAILABLE_IN_STOCK
                ? ElectricalPartStatus.NOT_STARTED
                : status;
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private void applyPartWorkflowFields(ElectricalPart part, ElectricalPartRequest request) {
        part.setMake(blankToNull(request.make()));
        ElectricalModeOfPurchase mode = request.modeOfPurchase() == null
                ? ElectricalModeOfPurchase.PURCHASE
                : request.modeOfPurchase();
        part.setModeOfPurchase(mode);
        ElectricalPartStatus status = request.partStatus() == null
                ? ElectricalPartStatus.NOT_STARTED
                : request.partStatus();
        part.setPartStatus(normalizePartStatus(mode, status));
        part.setFilePath(blankToNull(request.filePath()));
        part.setStartDate(request.startDate() == null ? LocalDate.now() : request.startDate());
        part.setCompletedDate(mode == ElectricalModeOfPurchase.STOCK ? null : request.completedDate());
    }
}
