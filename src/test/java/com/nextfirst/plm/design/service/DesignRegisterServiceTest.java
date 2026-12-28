package com.nextfirst.plm.design.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.util.ReflectionTestUtils;

import com.nextfirst.plm.auth.service.AuthAuditService;
import com.nextfirst.plm.auth.service.AuthorizationService;
import com.nextfirst.plm.design.dto.DesignMainAssemblyRequest;
import com.nextfirst.plm.design.dto.DesignPartsRequest;
import com.nextfirst.plm.design.dto.DesignPartStatusRequest;
import com.nextfirst.plm.design.dto.DesignSubAssemblyRequest;
import com.nextfirst.plm.design.entity.DesignMainAssembly;
import com.nextfirst.plm.design.entity.DesignParts;
import com.nextfirst.plm.design.entity.DesignSubAssembly;
import com.nextfirst.plm.design.entity.ModeOfPurchase;
import com.nextfirst.plm.design.entity.PartStatus;
import com.nextfirst.plm.design.repository.DesignMainAssemblyRepository;
import com.nextfirst.plm.design.repository.DesignPartsRepository;
import com.nextfirst.plm.design.repository.DesignSubAssemblyRepository;
import com.nextfirst.plm.project.entity.Projects;
import com.nextfirst.plm.project.repository.ProjectRepository;
import com.nextfirst.plm.sourcing.entity.AvailabilityStatus;
import com.nextfirst.plm.sourcing.entity.ProjectStockItem;
import com.nextfirst.plm.sourcing.repository.ProjectStockItemRepository;

class DesignRegisterServiceTest {
    private final DesignMainAssemblyRepository mainAssemblyRepository = mock(DesignMainAssemblyRepository.class);
    private final DesignSubAssemblyRepository subAssemblyRepository = mock(DesignSubAssemblyRepository.class);
    private final DesignPartsRepository partsRepository = mock(DesignPartsRepository.class);
    private final ProjectRepository projectRepository = mock(ProjectRepository.class);
    private final AuthorizationService authorizationService = mock(AuthorizationService.class);
    private final AuthAuditService auditService = mock(AuthAuditService.class);
    private final DesignPartEditRequestService editRequestService = mock(DesignPartEditRequestService.class);
    private final ProjectStockItemRepository stockRepository = mock(ProjectStockItemRepository.class);

    private final DesignRegisterService service = new DesignRegisterService(
            mainAssemblyRepository,
            subAssemblyRepository,
            partsRepository,
            projectRepository,
            authorizationService,
            auditService,
            editRequestService,
            stockRepository);

    private Projects project;
    private DesignMainAssembly mainAssembly;
    private DesignSubAssembly subAssembly;
    private Authentication authentication;

    @BeforeEach
    void setUp() {
        project = new Projects();
        ReflectionTestUtils.setField(project, "id", 1L);
        mainAssembly = new DesignMainAssembly();
        mainAssembly.setProject(project);
        ReflectionTestUtils.setField(mainAssembly, "id", 10L);
        subAssembly = new DesignSubAssembly();
        subAssembly.setMainAssembly(mainAssembly);
        ReflectionTestUtils.setField(subAssembly, "id", 20L);
        authentication = UsernamePasswordAuthenticationToken.authenticated(
                "designer@example.com", "token", java.util.List.of());

        when(projectRepository.findById(1L)).thenReturn(Optional.of(project));
        when(mainAssemblyRepository.findByIdAndProjectId(10L, 1L)).thenReturn(Optional.of(mainAssembly));
        when(subAssemblyRepository.findByIdAndMainAssemblyProjectId(20L, 1L))
                .thenReturn(Optional.of(subAssembly));
        when(partsRepository.save(any(DesignParts.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void partCanBeAssignedToSubAssemblyAndStoresOnlyItsPath() {
        var response = service.createPart(1L, new DesignPartsRequest(
                10L, 20L, "P-100", "Bracket", new BigDecimal("2"),
                "Mounting bracket", "in-house", "C:\\designs\\P-100.pdf",
                LocalDate.of(2026, 10, 21), null,
                ModeOfPurchase.MANUFACTURE, PartStatus.IN_PROGRESS), authentication);

        assertEquals(10L, response.mainAssemblyId());
        assertEquals(20L, response.subAssemblyId());
        assertEquals("C:\\designs\\P-100.pdf", response.filePath());
        assertEquals(ModeOfPurchase.MANUFACTURE, response.modeOfPurchase());
        assertEquals(PartStatus.IN_PROGRESS, response.partStatus());
        assertEquals("designer@example.com", response.createdBy());
        assertEquals(LocalDate.now(), response.startDate());
        assertNull(response.completedDate());
        verify(partsRepository).save(any(DesignParts.class));
    }

    @Test
    void partCanBeAssignedDirectlyToMainAssembly() {
        var response = service.createPart(1L, new DesignPartsRequest(
                10L, null, "P-101", "Cover", BigDecimal.ONE,
                null, null, "C:\\designs\\P-101.pdf", null, null,
                null, null), authentication);

        assertEquals(10L, response.mainAssemblyId());
        assertNull(response.subAssemblyId());
        assertEquals(ModeOfPurchase.PURCHASE, response.modeOfPurchase());
        assertEquals(PartStatus.NOT_STARTED, response.partStatus());
        assertEquals(LocalDate.now(), response.startDate());
        assertNull(response.completedDate());
    }

    @Test
    void createsReadyPartWithCurrentCompletionDateForSystemAdmin() {
        when(authorizationService.isSystemAdmin(authentication)).thenReturn(true);

        var response = service.createPart(1L, new DesignPartsRequest(
                10L, null, "P-102", "Panel", BigDecimal.ONE,
                null, null, null, null, null, null, PartStatus.READY_TO_PURCHASE),
                authentication);

        assertEquals(LocalDate.now(), response.startDate());
        assertEquals(LocalDate.now(), response.completedDate());
    }

    @Test
    void rejectsSubAssemblyFromAnotherMainAssembly() {
        DesignMainAssembly otherMainAssembly = new DesignMainAssembly();
        ReflectionTestUtils.setField(otherMainAssembly, "id", 11L);
        subAssembly.setMainAssembly(otherMainAssembly);

        assertThrows(IllegalArgumentException.class, () -> service.createPart(1L, new DesignPartsRequest(
                10L, 20L, "P-103", "Panel", BigDecimal.ONE,
                null, null, null, null, null, null, null), authentication));

        verify(partsRepository, never()).save(any(DesignParts.class));
    }

    @Test
    void updatesPartStatusAndReturnsUpdatedPart() {
        DesignParts part = new DesignParts();
        part.setMainAssembly(mainAssembly);
        part.setPartNumber("P-104");
        part.setPartName("Bearing");
        part.setQuantity(BigDecimal.ONE);
        part.setPartStatus(PartStatus.NOT_STARTED);
        ReflectionTestUtils.setField(part, "id", 30L);
        when(partsRepository.findByIdAndMainAssemblyProjectId(30L, 1L)).thenReturn(Optional.of(part));

        var response = service.updatePartStatus(
                1L, 30L, new DesignPartStatusRequest(PartStatus.READY_TO_PURCHASE), authentication);

        assertEquals(PartStatus.READY_TO_PURCHASE, response.partStatus());
        assertEquals(LocalDate.now(), response.completedDate());
        verify(partsRepository).save(part);
        verify(auditService).record(
                "DESIGN_PART_STATUS_UPDATED", "DESIGN_PART", 30L, "NOT_STARTED -> READY_TO_PURCHASE");
    }

    @Test
    void nonAdminCannotChangeReadyPartStatus() {
        DesignParts part = new DesignParts();
        part.setMainAssembly(mainAssembly);
        part.setPartNumber("P-105");
        part.setPartName("Bearing");
        part.setQuantity(BigDecimal.ONE);
        part.setPartStatus(PartStatus.READY_TO_PURCHASE);
        ReflectionTestUtils.setField(part, "id", 31L);
        when(partsRepository.findByIdAndMainAssemblyProjectId(31L, 1L)).thenReturn(Optional.of(part));
        doThrow(new AccessDeniedException("Only the approved requester can edit this part"))
                .when(editRequestService).consumeApprovedEdit(part, authentication, ModeOfPurchase.PURCHASE);

        assertThrows(AccessDeniedException.class, () -> service.updatePartStatus(
                1L, 31L, new DesignPartStatusRequest(PartStatus.IN_PROGRESS), authentication));

        verify(partsRepository, never()).save(any(DesignParts.class));
    }

    @Test
    void allowsSystemAdminToChangeReadyPartStatus() {
        DesignParts part = new DesignParts();
        part.setMainAssembly(mainAssembly);
        part.setPartNumber("P-106");
        part.setPartName("Bearing");
        part.setQuantity(BigDecimal.ONE);
        part.setPartStatus(PartStatus.READY_TO_PURCHASE);
        ReflectionTestUtils.setField(part, "id", 32L);
        when(partsRepository.findByIdAndMainAssemblyProjectId(32L, 1L)).thenReturn(Optional.of(part));
        when(authorizationService.isSystemAdmin(authentication)).thenReturn(true);

        var response = service.updatePartStatus(
                1L, 32L, new DesignPartStatusRequest(PartStatus.IN_PROGRESS), authentication);

        assertEquals(PartStatus.IN_PROGRESS, response.partStatus());
        assertNull(response.completedDate());
        verify(partsRepository).save(part);
    }

    @Test
    void allowsDesignerToCreatePartAsReadyForPurchase() {
        when(authorizationService.isSystemAdmin(authentication)).thenReturn(false);

        var response = service.createPart(1L, new DesignPartsRequest(
                10L, null, "P-107", "Bearing", BigDecimal.ONE,
                null, null, null, null, null, ModeOfPurchase.PURCHASE, PartStatus.READY_TO_PURCHASE),
                authentication);

        assertEquals(PartStatus.READY_TO_PURCHASE, response.partStatus());
        assertEquals(LocalDate.now(), response.completedDate());
        verify(partsRepository).save(any(DesignParts.class));
    }

    @Test
    void nonAdminCannotEditPartAlreadyReadyForPurchase() {
        DesignParts part = new DesignParts();
        part.setMainAssembly(mainAssembly);
        part.setPartNumber("P-108");
        part.setPartName("Bearing");
        part.setQuantity(BigDecimal.ONE);
        part.setPartStatus(PartStatus.READY_TO_PURCHASE);
        ReflectionTestUtils.setField(part, "id", 33L);
        when(partsRepository.findByIdAndMainAssemblyProjectId(33L, 1L)).thenReturn(Optional.of(part));
        doThrow(new AccessDeniedException("Only the approved requester can edit this part"))
                .when(editRequestService).consumeApprovedEdit(part, authentication, ModeOfPurchase.PURCHASE);

        assertThrows(AccessDeniedException.class, () -> service.updatePart(1L, 33L, new DesignPartsRequest(
                10L, null, "P-108", "Updated bearing", BigDecimal.ONE,
                null, null, null, null, null, ModeOfPurchase.PURCHASE, PartStatus.READY_TO_PURCHASE),
                authentication));

        verify(partsRepository, never()).save(any(DesignParts.class));
    }

    @Test
    void systemAdminCanEditPartAlreadyReadyForPurchase() {
        DesignParts part = new DesignParts();
        part.setMainAssembly(mainAssembly);
        part.setPartNumber("P-108");
        part.setPartName("Bearing");
        part.setQuantity(BigDecimal.ONE);
        part.setPartStatus(PartStatus.READY_TO_PURCHASE);
        ReflectionTestUtils.setField(part, "id", 33L);
        when(partsRepository.findByIdAndMainAssemblyProjectId(33L, 1L)).thenReturn(Optional.of(part));
        when(authorizationService.isSystemAdmin(authentication)).thenReturn(true);

        var response = service.updatePart(1L, 33L, new DesignPartsRequest(
                10L, null, "P-108", "Updated bearing", BigDecimal.ONE,
                null, null, null, null, null, ModeOfPurchase.PURCHASE, PartStatus.READY_TO_PURCHASE),
                authentication);

        assertEquals("Updated bearing", response.partName());
        verify(partsRepository).save(part);
    }

    @Test
    void approvedDesignerCanEditReadyPartAndChangeItsStatusWithoutChangingMode() {
        DesignParts part = new DesignParts();
        part.setMainAssembly(mainAssembly);
        part.setPartNumber("P-108");
        part.setPartName("Bearing");
        part.setQuantity(BigDecimal.ONE);
        part.setModeOfPurchase(ModeOfPurchase.PURCHASE);
        part.setPartStatus(PartStatus.READY_TO_PURCHASE);
        ReflectionTestUtils.setField(part, "id", 33L);
        when(partsRepository.findByIdAndMainAssemblyProjectId(33L, 1L)).thenReturn(Optional.of(part));

        var response = service.updatePart(1L, 33L, new DesignPartsRequest(
                10L, null, "P-108", "Updated bearing", BigDecimal.ONE,
                null, null, null, null, null, ModeOfPurchase.PURCHASE, PartStatus.IN_PROGRESS),
                authentication);

        assertEquals(PartStatus.IN_PROGRESS, response.partStatus());
        assertEquals(ModeOfPurchase.PURCHASE, response.modeOfPurchase());
        verify(editRequestService).consumeApprovedEdit(part, authentication, ModeOfPurchase.PURCHASE);
        verify(partsRepository).save(part);
    }

    @Test
    void changingUnavailableStockPartToPurchaseUsesTheFullBomQuantity() {
        DesignParts part = new DesignParts();
        part.setMainAssembly(mainAssembly);
        part.setPartNumber("P-110");
        part.setPartName("Bearing");
        part.setQuantity(new BigDecimal("5"));
        part.setModeOfPurchase(ModeOfPurchase.STOCK);
        part.setPartStatus(PartStatus.AVAILABLE_IN_STOCK);
        ReflectionTestUtils.setField(part, "id", 35L);
        ProjectStockItem stockItem = new ProjectStockItem();
        stockItem.setRequiredQuantity(new BigDecimal("5"));
        stockItem.setAvailabilityStatus(AvailabilityStatus.UNAVAILABLE);
        when(partsRepository.findByIdAndMainAssemblyProjectId(35L, 1L)).thenReturn(Optional.of(part));
        when(stockRepository.findByDesignPartId(35L)).thenReturn(Optional.of(stockItem));

        service.updatePart(1L, 35L, new DesignPartsRequest(
                10L, null, "P-110", "Bearing", new BigDecimal("5"),
                null, null, null, null, null, ModeOfPurchase.PURCHASE, PartStatus.READY_TO_PURCHASE),
                authentication);

        assertEquals(new BigDecimal("5"), part.getQuantity());
        assertEquals(ModeOfPurchase.PURCHASE, part.getModeOfPurchase());
        assertEquals(PartStatus.READY_TO_PURCHASE, part.getPartStatus());
        verify(partsRepository).save(part);
    }

    @Test
    void updatesPartDetailsAndKeepsCreatorAndStartDate() {
        DesignParts part = new DesignParts();
        part.setMainAssembly(mainAssembly);
        part.setPartNumber("P-109");
        part.setPartName("Old name");
        part.setQuantity(BigDecimal.ONE);
        part.setModeOfPurchase(ModeOfPurchase.PURCHASE);
        part.setPartStatus(PartStatus.NOT_STARTED);
        part.setCreatedBy("original@example.com");
        part.setStartDate(LocalDate.of(2026, 1, 2));
        ReflectionTestUtils.setField(part, "id", 34L);
        when(partsRepository.findByIdAndMainAssemblyProjectId(34L, 1L)).thenReturn(Optional.of(part));

        var response = service.updatePart(1L, 34L, new DesignPartsRequest(
                10L, null, "P-109", "Updated name", new BigDecimal("3"),
                "Updated description", "in-house", "C:\\designs\\P-109.pdf",
                LocalDate.now(), null, ModeOfPurchase.MANUFACTURE, PartStatus.IN_PROGRESS),
                authentication);

        assertEquals("Updated name", response.partName());
        assertEquals(new BigDecimal("3"), response.quantity());
        assertEquals("original@example.com", response.createdBy());
        assertEquals(LocalDate.of(2026, 1, 2), response.startDate());
        assertNull(response.completedDate());
        verify(partsRepository).save(part);
    }

    @Test
    void workspaceListsSubAssemblyPartsOnlyUnderTheirSubAssembly() {
        DesignParts part = new DesignParts();
        part.setMainAssembly(mainAssembly);
        part.setSubAssembly(subAssembly);
        part.setPartNumber("P-100");
        part.setPartName("Bracket");
        part.setQuantity(BigDecimal.ONE);

        when(mainAssemblyRepository.findByProjectIdOrderById(1L)).thenReturn(List.of(mainAssembly));
        when(subAssemblyRepository.findByMainAssemblyIdOrderById(10L)).thenReturn(List.of(subAssembly));
        when(partsRepository.findByMainAssemblyIdOrderByPartNumber(10L)).thenReturn(List.of(part));
        when(partsRepository.findBySubAssemblyIdOrderByPartNumber(20L)).thenReturn(List.of(part));
        when(authorizationService.hasProjectPermission(authentication, 1L, "PARTS_READ", "DESIGN"))
                .thenReturn(true);

        var workspace = service.workspace(1L, authentication);

        assertEquals(0, workspace.mainAssemblies().get(0).parts().size());
        assertEquals(1, workspace.mainAssemblies().get(0).subAssemblies().get(0).parts().size());
    }

    @Test
    void projectReadAloneDoesNotGrantDesignAreaAccess() {
        DesignParts part = new DesignParts();
        part.setMainAssembly(mainAssembly);
        part.setSubAssembly(subAssembly);
        part.setPartNumber("P-108");
        part.setPartName("Bracket");
        part.setQuantity(BigDecimal.ONE);

        when(mainAssemblyRepository.findByProjectIdOrderById(1L)).thenReturn(List.of(mainAssembly));
        when(subAssemblyRepository.findByMainAssemblyIdOrderById(10L)).thenReturn(List.of(subAssembly));
        when(partsRepository.findByMainAssemblyIdOrderByPartNumber(10L)).thenReturn(List.of());
        when(partsRepository.findBySubAssemblyIdOrderByPartNumber(20L)).thenReturn(List.of(part));
        when(authorizationService.hasProjectPermission(authentication, 1L, "PROJECT_READ", null))
                .thenReturn(true);

        var workspace = service.workspace(1L, authentication);

        assertFalse(workspace.permissions().canReadParts());
        assertEquals(0, workspace.mainAssemblies().get(0).subAssemblies().get(0).parts().size());
        assertFalse(workspace.permissions().canUpdateParts());
    }

    @Test
    void designWritersCanOverrideReadyPartLock() {
        when(mainAssemblyRepository.findByProjectIdOrderById(1L)).thenReturn(List.of());
        when(authorizationService.hasProjectPermission(authentication, 1L, "PARTS_UPDATE", "DESIGN"))
                .thenReturn(true);
        when(authorizationService.hasProjectPermission(authentication, 1L, "ASSEMBLY_UPDATE", "DESIGN"))
                .thenReturn(true);

        var workspace = service.workspace(1L, authentication);

        assertTrue(workspace.permissions().canUpdateParts());
        assertTrue(workspace.permissions().canUpdateAssemblies());
    }

    @Test
    void updatesMainAssemblyAndRecordsAuditEvent() {
        mainAssembly.setAssemblyNumber("A-100");
        when(mainAssemblyRepository.save(mainAssembly)).thenReturn(mainAssembly);

        var response = service.updateMainAssembly(
                1L, 10L, new DesignMainAssemblyRequest(" A-101 ", " Frame ", " Updated "), authentication);

        assertEquals("A-101", response.assemblyNumber());
        assertEquals("Frame", response.name());
        assertEquals("Updated", response.description());
        verify(auditService).record("DESIGN_MAIN_ASSEMBLY_UPDATED", "DESIGN_MAIN_ASSEMBLY", 10L, "A-101");
    }

    @Test
    void updatesSubAssemblyAndRecordsAuditEvent() {
        subAssembly.setAssemblyNumber("S-100");
        when(subAssemblyRepository.save(subAssembly)).thenReturn(subAssembly);

        var response = service.updateSubAssembly(
                1L, 20L, new DesignSubAssemblyRequest("S-101", "Bracket", ""), authentication);

        assertEquals("S-101", response.assemblyNumber());
        assertEquals("Bracket", response.name());
        assertNull(response.description());
        verify(auditService).record("DESIGN_SUB_ASSEMBLY_UPDATED", "DESIGN_SUB_ASSEMBLY", 20L, "S-101");
    }

    @Test
    void deletesPartAndRecordsAuditEvent() {
        DesignParts part = new DesignParts();
        part.setPartNumber("P-100");
        ReflectionTestUtils.setField(part, "id", 30L);
        when(partsRepository.findByIdAndMainAssemblyProjectId(30L, 1L)).thenReturn(Optional.of(part));

        service.deletePart(1L, 30L, authentication);

        verify(partsRepository).delete(part);
        verify(auditService).record("DESIGN_PART_DELETED", "DESIGN_PART", 30L, "P-100");
    }

    @Test
    void nonAdminCannotDeleteReadyPart() {
        DesignParts part = new DesignParts();
        part.setPartNumber("P-100");
        part.setPartStatus(PartStatus.READY_TO_PURCHASE);
        ReflectionTestUtils.setField(part, "id", 30L);
        when(partsRepository.findByIdAndMainAssemblyProjectId(30L, 1L)).thenReturn(Optional.of(part));
        when(authorizationService.isSystemAdmin(authentication)).thenReturn(false);

        assertThrows(AccessDeniedException.class, () -> service.deletePart(1L, 30L, authentication));

        verify(partsRepository, never()).delete(any(DesignParts.class));
    }

    @Test
    void deletesMainAssemblyAndRecordsAuditEvent() {
        mainAssembly.setAssemblyNumber("A-100");

        service.deleteMainAssembly(1L, 10L);

        verify(mainAssemblyRepository).delete(mainAssembly);
        verify(auditService).record("DESIGN_MAIN_ASSEMBLY_DELETED", "DESIGN_MAIN_ASSEMBLY", 10L, "A-100");
    }

    @Test
    void deletesSubAssemblyAndRecordsAuditEvent() {
        subAssembly.setAssemblyNumber("S-100");

        service.deleteSubAssembly(1L, 20L);

        verify(subAssemblyRepository).delete(subAssembly);
        verify(auditService).record("DESIGN_SUB_ASSEMBLY_DELETED", "DESIGN_SUB_ASSEMBLY", 20L, "S-100");
    }
}
