package com.nextfirst.plm.design.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.util.ReflectionTestUtils;

import com.nextfirst.plm.auth.service.AuthAuditService;
import com.nextfirst.plm.auth.service.AuthorizationService;
import com.nextfirst.plm.design.dto.DesignPartEditRequestCreate;
import com.nextfirst.plm.design.dto.DesignPartEditRequestReview;
import com.nextfirst.plm.design.entity.DesignMainAssembly;
import com.nextfirst.plm.design.entity.DesignPartEditRequest;
import com.nextfirst.plm.design.entity.DesignPartEditRequestStatus;
import com.nextfirst.plm.design.entity.DesignParts;
import com.nextfirst.plm.design.entity.ModeOfPurchase;
import com.nextfirst.plm.design.entity.PartStatus;
import com.nextfirst.plm.design.repository.DesignPartEditRequestRepository;
import com.nextfirst.plm.design.repository.DesignPartsRepository;
import com.nextfirst.plm.project.entity.Projects;
import com.nextfirst.plm.project.repository.ProjectRepository;

class DesignPartEditRequestServiceTest {
    private final DesignPartsRepository partsRepository = mock(DesignPartsRepository.class);
    private final DesignPartEditRequestRepository editRequestRepository =
            mock(DesignPartEditRequestRepository.class);
    private final ProjectRepository projectRepository = mock(ProjectRepository.class);
    private final AuthorizationService authorizationService = mock(AuthorizationService.class);
    private final AuthAuditService auditService = mock(AuthAuditService.class);
    private final DesignPartEditRequestService service = new DesignPartEditRequestService(
            partsRepository, editRequestRepository, projectRepository, authorizationService, auditService);

    private final Authentication designer = UsernamePasswordAuthenticationToken.authenticated(
            "designer@example.com", "token", java.util.List.of());
    private final Authentication purchaser = UsernamePasswordAuthenticationToken.authenticated(
            "purchaser@example.com", "token", java.util.List.of());
    private DesignParts part;
    private DesignPartEditRequest editRequest;

    @BeforeEach
    void setUp() {
        Projects project = new Projects();
        ReflectionTestUtils.setField(project, "id", 1L);
        DesignMainAssembly assembly = new DesignMainAssembly();
        assembly.setProject(project);
        assembly.setAssemblyNumber("MAIN-1");
        assembly.setName("Main assembly");
        part = new DesignParts();
        part.setMainAssembly(assembly);
        part.setPartNumber("P-100");
        part.setPartName("Bearing");
        part.setQuantity(BigDecimal.ONE);
        part.setModeOfPurchase(ModeOfPurchase.PURCHASE);
        part.setPartStatus(PartStatus.READY_TO_PURCHASE);
        ReflectionTestUtils.setField(part, "id", 10L);

        editRequest = new DesignPartEditRequest();
        editRequest.setDesignPart(part);
        editRequest.setModeOfPurchase(ModeOfPurchase.PURCHASE);
        editRequest.setStatus(DesignPartEditRequestStatus.APPROVED);
        editRequest.setRequestedBy("designer@example.com");
        editRequest.setReason("Correct the part specification");
        editRequest.setRequestedPartVersion(part.getVersion());
        editRequest.setApprovedPartVersion(part.getVersion());
        ReflectionTestUtils.setField(editRequest, "id", 20L);

        when(projectRepository.findById(1L)).thenReturn(Optional.of(project));
        when(partsRepository.findForUpdate(10L, 1L)).thenReturn(Optional.of(part));
        when(editRequestRepository.save(any(DesignPartEditRequest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(authorizationService.isSystemAdmin(any(Authentication.class))).thenReturn(false);
    }

    @Test
    void createsModeRoutedPendingRequestForReadyPart() {
        when(authorizationService.hasProjectPermission(designer, 1L, "PARTS_UPDATE", "DESIGN"))
                .thenReturn(true);
        when(editRequestRepository.existsByDesignPartIdAndStatusIn(10L, Set.of(
                DesignPartEditRequestStatus.PENDING, DesignPartEditRequestStatus.APPROVED)))
                .thenReturn(false);

        var response = service.requestEdit(
                1L, 10L, new DesignPartEditRequestCreate("  Correct the part specification  "), designer);

        assertEquals(ModeOfPurchase.PURCHASE, response.modeOfPurchase());
        assertEquals(DesignPartEditRequestStatus.PENDING, response.status());
        assertEquals("Correct the part specification", response.reason());
        assertEquals("MAIN-1", response.mainAssemblyNumber());
        verify(editRequestRepository).save(any(DesignPartEditRequest.class));
    }

    @Test
    void blocksDuplicateActiveRequests() {
        when(authorizationService.hasProjectPermission(designer, 1L, "PARTS_UPDATE", "DESIGN"))
                .thenReturn(true);
        when(editRequestRepository.existsByDesignPartIdAndStatusIn(10L, Set.of(
                DesignPartEditRequestStatus.PENDING, DesignPartEditRequestStatus.APPROVED)))
                .thenReturn(true);

        assertThrows(IllegalArgumentException.class, () -> service.requestEdit(
                1L, 10L, new DesignPartEditRequestCreate("Change needed"), designer));

        verify(editRequestRepository, never()).save(any(DesignPartEditRequest.class));
    }

    @Test
    void routesApprovalPermissionByPurchaseModeAndApproves() {
        editRequest.setStatus(DesignPartEditRequestStatus.PENDING);
        when(editRequestRepository.findByIdAndDesignPartMainAssemblyProjectId(20L, 1L))
                .thenReturn(Optional.of(editRequest));
        when(authorizationService.hasProjectPermission(
                purchaser, 1L, "PURCHASE_COMPONENTS_UPDATE", "PURCHASE")).thenReturn(true);

        var response = service.review(1L, 20L,
                new DesignPartEditRequestReview(DesignPartEditRequestReview.Decision.APPROVE, "Approved"),
                purchaser);

        assertEquals(DesignPartEditRequestStatus.APPROVED, response.status());
        assertEquals("purchaser@example.com", response.reviewedBy());
        assertEquals("Approved", response.reviewComment());
    }

    @Test
    void deniesApprovalWithoutMatchingModePermission() {
        editRequest.setStatus(DesignPartEditRequestStatus.PENDING);
        when(editRequestRepository.findByIdAndDesignPartMainAssemblyProjectId(20L, 1L))
                .thenReturn(Optional.of(editRequest));
        when(authorizationService.hasProjectPermission(
                purchaser, 1L, "PURCHASE_COMPONENTS_UPDATE", "PURCHASE")).thenReturn(false);

        assertThrows(AccessDeniedException.class, () -> service.review(1L, 20L,
                new DesignPartEditRequestReview(DesignPartEditRequestReview.Decision.APPROVE, null), purchaser));
    }

    @Test
    void consumesApprovalOnlyForItsDesignerAndPreservesMode() {
        when(editRequestRepository.findFirstByDesignPartIdAndStatusOrderByRequestedAtDesc(
                10L, DesignPartEditRequestStatus.APPROVED)).thenReturn(Optional.of(editRequest));

        service.consumeApprovedEdit(part, designer, ModeOfPurchase.PURCHASE);

        assertEquals(DesignPartEditRequestStatus.CONSUMED, editRequest.getStatus());
        verify(editRequestRepository).save(editRequest);
    }

    @Test
    void rejectsAnotherDesignersEditAndModeChanges() {
        when(editRequestRepository.findFirstByDesignPartIdAndStatusOrderByRequestedAtDesc(
                10L, DesignPartEditRequestStatus.APPROVED)).thenReturn(Optional.of(editRequest));

        assertThrows(AccessDeniedException.class, () ->
                service.consumeApprovedEdit(part, purchaser, ModeOfPurchase.PURCHASE));
        assertThrows(AccessDeniedException.class, () ->
                service.consumeApprovedEdit(part, designer, ModeOfPurchase.MANUFACTURE));

        verify(editRequestRepository, never()).save(editRequest);
    }

    @Test
    void expiresApprovalWhenPartChangedAfterReview() {
        ReflectionTestUtils.setField(part, "version", 1L);
        when(projectRepository.findById(1L)).thenReturn(Optional.of(new Projects()));
        when(editRequestRepository
                .findByDesignPartMainAssemblyProjectIdAndRequestedByOrderByRequestedAtDesc(
                        1L, "designer@example.com"))
                .thenReturn(java.util.List.of(editRequest));
        when(authorizationService.hasProjectPermission(designer, 1L, "PARTS_READ", "DESIGN"))
                .thenReturn(true);

        var requests = service.myRequests(1L, designer);

        assertEquals(DesignPartEditRequestStatus.EXPIRED, requests.get(0).status());
        assertEquals(DesignPartEditRequestStatus.APPROVED, editRequest.getStatus());
        verify(editRequestRepository, never()).save(editRequest);
    }

    @Test
    void returnsProjectHistoryForUsersWithDesignReadPermission() {
        when(authorizationService.hasProjectPermission(designer, 1L, "PARTS_READ", "DESIGN"))
                .thenReturn(true);
        when(editRequestRepository.findByDesignPartMainAssemblyProjectIdOrderByRequestedAtDesc(1L))
                .thenReturn(java.util.List.of(editRequest));

        var requests = service.history(1L, designer);

        assertEquals(1, requests.size());
        assertEquals("designer@example.com", requests.get(0).requestedBy());
        assertEquals(DesignPartEditRequestStatus.APPROVED, requests.get(0).status());
    }

    @Test
    void deniesProjectHistoryWithoutDesignReadPermission() {
        when(authorizationService.hasProjectPermission(designer, 1L, "PARTS_READ", "DESIGN"))
                .thenReturn(false);
        when(authorizationService.hasProjectPermission(designer, 1L, "DESIGN_READ", "DESIGN"))
                .thenReturn(false);
        when(authorizationService.hasProjectPermission(designer, 1L, "PARTS_UPDATE", "DESIGN"))
                .thenReturn(false);

        assertThrows(AccessDeniedException.class, () -> service.history(1L, designer));

        verify(editRequestRepository, never())
                .findByDesignPartMainAssemblyProjectIdOrderByRequestedAtDesc(1L);
    }
}
