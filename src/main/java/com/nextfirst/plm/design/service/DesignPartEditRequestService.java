package com.nextfirst.plm.design.service;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nextfirst.plm.auth.service.AuthAuditService;
import com.nextfirst.plm.auth.service.AuthorizationService;
import com.nextfirst.plm.design.dto.DesignPartEditRequestCreate;
import com.nextfirst.plm.design.dto.DesignPartEditRequestQueueResponse;
import com.nextfirst.plm.design.dto.DesignPartEditRequestResponse;
import com.nextfirst.plm.design.dto.DesignPartEditRequestReview;
import com.nextfirst.plm.design.entity.DesignPartEditRequest;
import com.nextfirst.plm.design.entity.DesignPartEditRequestStatus;
import com.nextfirst.plm.design.entity.DesignParts;
import com.nextfirst.plm.design.entity.ModeOfPurchase;
import com.nextfirst.plm.design.entity.PartStatus;
import com.nextfirst.plm.design.exception.DesignResourceNotFoundException;
import com.nextfirst.plm.design.repository.DesignPartEditRequestRepository;
import com.nextfirst.plm.design.repository.DesignPartsRepository;
import com.nextfirst.plm.project.exception.ProjectNotFoundException;
import com.nextfirst.plm.project.repository.ProjectRepository;

@Service
public class DesignPartEditRequestService {
    private static final String DESIGN_AREA = "DESIGN";
    private static final Set<DesignPartEditRequestStatus> ACTIVE_REQUEST_STATUSES =
            Set.of(DesignPartEditRequestStatus.PENDING, DesignPartEditRequestStatus.APPROVED);

    private final DesignPartsRepository partsRepository;
    private final DesignPartEditRequestRepository editRequestRepository;
    private final ProjectRepository projectRepository;
    private final AuthorizationService authorizationService;
    private final AuthAuditService auditService;

    public DesignPartEditRequestService(
            DesignPartsRepository partsRepository,
            DesignPartEditRequestRepository editRequestRepository,
            ProjectRepository projectRepository,
            AuthorizationService authorizationService,
            AuthAuditService auditService) {
        this.partsRepository = partsRepository;
        this.editRequestRepository = editRequestRepository;
        this.projectRepository = projectRepository;
        this.authorizationService = authorizationService;
        this.auditService = auditService;
    }

    @Transactional
    public DesignPartEditRequestResponse requestEdit(
            Long projectId,
            Long partId,
            DesignPartEditRequestCreate request,
            Authentication authentication) {
        requirePermission(authentication, projectId, "PARTS_UPDATE", DESIGN_AREA);
        DesignParts part = partsRepository.findForUpdate(partId, projectId)
                .orElseThrow(() -> new DesignResourceNotFoundException("Part", partId));
        ModeOfPurchase mode = effectiveMode(part.getModeOfPurchase());
        if (part.getPartStatus() != PartStatus.READY_TO_PURCHASE
                || !isProcurementMode(mode)) {
            throw new IllegalArgumentException(
                    "Edit requests are only available for parts ready for Purchase or Sourcing");
        }
        if (authorizationService.isSystemAdmin(authentication)) {
            throw new IllegalArgumentException("System administrators can edit ready parts directly");
        }
        expireStaleRequest(part);
        if (editRequestRepository.existsByDesignPartIdAndStatusIn(partId, ACTIVE_REQUEST_STATUSES)) {
            throw new IllegalArgumentException("An edit request is already active for this part");
        }

        DesignPartEditRequest editRequest = new DesignPartEditRequest();
        editRequest.setDesignPart(part);
        editRequest.setModeOfPurchase(mode);
        editRequest.setStatus(DesignPartEditRequestStatus.PENDING);
        editRequest.setRequestedBy(authentication.getName());
        editRequest.setReason(request.reason().trim());
        editRequest.setRequestedPartVersion(part.getVersion());
        editRequest = editRequestRepository.save(editRequest);
        auditService.record("DESIGN_PART_EDIT_REQUESTED", "DESIGN_PART_EDIT_REQUEST",
                editRequest.getId(), part.getPartNumber());
        return response(editRequest);
    }

    @Transactional(readOnly = true)
    public List<DesignPartEditRequestResponse> myRequests(Long projectId, Authentication authentication) {
        requireProject(projectId);
        if (!canReadDesignParts(authentication, projectId)) {
            throw new AccessDeniedException("You do not have permission to view design parts");
        }
        List<DesignPartEditRequest> requests = editRequestRepository
                .findByDesignPartMainAssemblyProjectIdAndRequestedByOrderByRequestedAtDesc(
                        projectId, authentication.getName());
        return requests.stream().map(this::response).toList();
    }

    @Transactional(readOnly = true)
    public List<DesignPartEditRequestResponse> history(Long projectId, Authentication authentication) {
        requireProject(projectId);
        if (!canReadDesignParts(authentication, projectId)) {
            throw new AccessDeniedException("You do not have permission to view design parts");
        }
        return editRequestRepository
                .findByDesignPartMainAssemblyProjectIdOrderByRequestedAtDesc(projectId)
                .stream()
                .map(this::response)
                .toList();
    }

    @Transactional(readOnly = true)
    public DesignPartEditRequestQueueResponse reviewQueue(
            Long projectId, ModeOfPurchase modeOfPurchase, Authentication authentication) {
        requireProject(projectId);
        if (!isProcurementMode(modeOfPurchase)) {
            throw new IllegalArgumentException("Edit requests can only be reviewed in Purchase or Sourcing");
        }
        String area = areaFor(modeOfPurchase);
        requirePermission(authentication, projectId, readPermissionFor(modeOfPurchase), area);
        boolean canReview = authorizationService.hasProjectPermission(
                authentication, projectId, updatePermissionFor(modeOfPurchase), area);
        List<DesignPartEditRequestResponse> requests = editRequestRepository
                .findByDesignPartMainAssemblyProjectIdAndModeOfPurchaseAndStatusOrderByRequestedAtAsc(
                        projectId, modeOfPurchase, DesignPartEditRequestStatus.PENDING)
                .stream()
                .filter(request -> !isStaleRequest(request, request.getDesignPart()))
                .map(this::response)
                .toList();
        return new DesignPartEditRequestQueueResponse(canReview, requests);
    }

    @Transactional
    public DesignPartEditRequestResponse review(
            Long projectId,
            Long requestId,
            DesignPartEditRequestReview request,
            Authentication authentication) {
        DesignPartEditRequest editRequest = editRequestRepository
                .findByIdAndDesignPartMainAssemblyProjectId(requestId, projectId)
                .orElseThrow(() -> new DesignResourceNotFoundException("Part edit request", requestId));
        ModeOfPurchase mode = editRequest.getModeOfPurchase();
        if (!isProcurementMode(mode)) {
            throw new IllegalArgumentException("This edit request has an unsupported Purchase mode");
        }
        requirePermission(authentication, projectId, updatePermissionFor(mode), areaFor(mode));
        if (editRequest.getStatus() != DesignPartEditRequestStatus.PENDING) {
            throw new IllegalArgumentException("This edit request has already been reviewed");
        }
        if (request.decision() == null) {
            throw new IllegalArgumentException("Select approve or reject for this edit request");
        }

        DesignParts part = editRequest.getDesignPart();
        ModeOfPurchase currentMode = effectiveMode(part.getModeOfPurchase());
        if (request.decision() == DesignPartEditRequestReview.Decision.APPROVE
                && (part.getPartStatus() != PartStatus.READY_TO_PURCHASE
                    || currentMode != editRequest.getModeOfPurchase()
                    || !Objects.equals(editRequest.getRequestedPartVersion(), part.getVersion()))) {
            throw new IllegalArgumentException(
                    "The part status or Purchase mode changed; reload the queue before reviewing this request");
        }

        DesignPartEditRequestStatus nextStatus =
                request.decision() == DesignPartEditRequestReview.Decision.APPROVE
                        ? DesignPartEditRequestStatus.APPROVED
                        : DesignPartEditRequestStatus.REJECTED;
        editRequest.setStatus(nextStatus);
        editRequest.setReviewedBy(authentication.getName());
        editRequest.setReviewedAt(Instant.now());
        editRequest.setReviewComment(blankToNull(request.comment()));
        editRequest.setApprovedPartVersion(nextStatus == DesignPartEditRequestStatus.APPROVED
                ? part.getVersion()
                : null);
        editRequest = editRequestRepository.save(editRequest);
        auditService.record("DESIGN_PART_EDIT_REQUEST_" + nextStatus, "DESIGN_PART_EDIT_REQUEST",
                editRequest.getId(), part.getPartNumber());
        return response(editRequest);
    }

    @Transactional
    public void consumeApprovedEdit(
            DesignParts part, Authentication authentication, ModeOfPurchase requestedMode) {
        if (part.getPartStatus() != PartStatus.READY_TO_PURCHASE
                || authorizationService.isSystemAdmin(authentication)) {
            return;
        }
        DesignPartEditRequest editRequest = editRequestRepository
                .findFirstByDesignPartIdAndStatusOrderByRequestedAtDesc(
                        part.getId(), DesignPartEditRequestStatus.APPROVED)
                .filter(request -> request.getRequestedBy().equals(authentication.getName()))
                .orElseThrow(() -> new AccessDeniedException(
                        "Only an administrator or the approved requester can edit parts marked Ready to purchase"));
        ModeOfPurchase currentMode = effectiveMode(part.getModeOfPurchase());
        if (editRequest.getModeOfPurchase() != currentMode || requestedMode != currentMode) {
            throw new AccessDeniedException(
                    "Mode of Purchase cannot be changed while using an approved edit request");
        }
        if (!Objects.equals(editRequest.getApprovedPartVersion(), part.getVersion())) {
            throw new AccessDeniedException(
                    "This approval is no longer current; submit a new edit request");
        }
        editRequest.setStatus(DesignPartEditRequestStatus.CONSUMED);
        editRequestRepository.save(editRequest);
        auditService.record("DESIGN_PART_EDIT_APPROVAL_CONSUMED", "DESIGN_PART_EDIT_REQUEST",
                editRequest.getId(), part.getPartNumber());
    }

    private boolean canReadDesignParts(Authentication authentication, Long projectId) {
        return authorizationService.hasProjectPermission(authentication, projectId, "PARTS_READ", DESIGN_AREA)
                || authorizationService.hasProjectPermission(authentication, projectId, "DESIGN_READ", DESIGN_AREA)
                || authorizationService.hasProjectPermission(authentication, projectId, "PARTS_UPDATE", DESIGN_AREA);
    }

    private void requirePermission(
            Authentication authentication, Long projectId, String permission, String area) {
        if (!authorizationService.hasProjectPermission(authentication, projectId, permission, area)) {
            throw new AccessDeniedException("You do not have permission to perform this edit request action");
        }
    }

    private void requireProject(Long projectId) {
        projectRepository.findById(projectId).orElseThrow(() -> new ProjectNotFoundException(projectId));
    }

    private static String areaFor(ModeOfPurchase modeOfPurchase) {
        return modeOfPurchase == ModeOfPurchase.PURCHASE ? "PURCHASE" : "MANUFACTURING";
    }

    private static String readPermissionFor(ModeOfPurchase modeOfPurchase) {
        return modeOfPurchase == ModeOfPurchase.PURCHASE
                ? "PURCHASE_COMPONENTS_READ"
                : "MANUFACTURING_COMPONENTS_READ";
    }

    private static String updatePermissionFor(ModeOfPurchase modeOfPurchase) {
        return modeOfPurchase == ModeOfPurchase.PURCHASE
                ? "PURCHASE_COMPONENTS_UPDATE"
                : "MANUFACTURING_COMPONENTS_UPDATE";
    }

    private static boolean isProcurementMode(ModeOfPurchase modeOfPurchase) {
        return modeOfPurchase == ModeOfPurchase.PURCHASE || modeOfPurchase == ModeOfPurchase.MANUFACTURE;
    }

    private void expireStaleRequest(DesignParts part) {
        ACTIVE_REQUEST_STATUSES.forEach(status ->
                editRequestRepository.findFirstByDesignPartIdAndStatusOrderByRequestedAtDesc(part.getId(), status)
                        .filter(request -> isStaleRequest(request, part))
                        .ifPresent(this::expireRequest));
    }

    private static boolean isStaleRequest(DesignPartEditRequest request, DesignParts part) {
        if (request.getStatus() == DesignPartEditRequestStatus.PENDING) {
            return part.getPartStatus() != PartStatus.READY_TO_PURCHASE
                    || effectiveMode(part.getModeOfPurchase()) != request.getModeOfPurchase()
                    || !Objects.equals(request.getRequestedPartVersion(), part.getVersion());
        }
        return request.getStatus() == DesignPartEditRequestStatus.APPROVED
                && (!Objects.equals(request.getApprovedPartVersion(), part.getVersion())
                    || effectiveMode(part.getModeOfPurchase()) != request.getModeOfPurchase());
    }

    private void expireRequest(DesignPartEditRequest request) {
        request.setStatus(DesignPartEditRequestStatus.EXPIRED);
        request.setReviewComment("Request expired because the part changed after it was submitted.");
        editRequestRepository.save(request);
        auditService.record("DESIGN_PART_EDIT_REQUEST_EXPIRED", "DESIGN_PART_EDIT_REQUEST",
                request.getId(), request.getDesignPart().getPartNumber());
    }

    private static ModeOfPurchase effectiveMode(ModeOfPurchase modeOfPurchase) {
        return modeOfPurchase == null ? ModeOfPurchase.PURCHASE : modeOfPurchase;
    }

    private DesignPartEditRequestResponse response(DesignPartEditRequest editRequest) {
        DesignParts part = editRequest.getDesignPart();
        boolean requestExpired = isStaleRequest(editRequest, part);
        return new DesignPartEditRequestResponse(
                editRequest.getId(),
                part.getId(),
                part.getPartNumber(),
                part.getPartName(),
                part.getMainAssembly().getAssemblyNumber(),
                part.getMainAssembly().getName(),
                part.getSubAssembly() == null ? null : part.getSubAssembly().getAssemblyNumber(),
                part.getSubAssembly() == null ? null : part.getSubAssembly().getName(),
                editRequest.getModeOfPurchase(),
                editRequest.getRequestedBy(),
                editRequest.getReason(),
                requestExpired ? DesignPartEditRequestStatus.EXPIRED : editRequest.getStatus(),
                editRequest.getRequestedAt(),
                editRequest.getReviewedBy(),
                editRequest.getReviewedAt(),
                requestExpired
                        ? "Request expired because the part changed after it was submitted."
                        : editRequest.getReviewComment());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
