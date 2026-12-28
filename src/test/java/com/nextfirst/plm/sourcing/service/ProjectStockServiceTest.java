package com.nextfirst.plm.sourcing.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.util.ReflectionTestUtils;

import com.nextfirst.plm.auth.service.AuthAuditService;
import com.nextfirst.plm.design.entity.DesignMainAssembly;
import com.nextfirst.plm.design.entity.DesignParts;
import com.nextfirst.plm.design.entity.ModeOfPurchase;
import com.nextfirst.plm.design.entity.PartStatus;
import com.nextfirst.plm.design.repository.DesignPartsRepository;
import com.nextfirst.plm.project.entity.Projects;
import com.nextfirst.plm.project.repository.ProjectRepository;
import com.nextfirst.plm.sourcing.dto.ProjectStockUpdateRequest;
import com.nextfirst.plm.sourcing.entity.AvailabilityStatus;
import com.nextfirst.plm.sourcing.entity.ProjectStockItem;
import com.nextfirst.plm.sourcing.repository.ProjectStockItemRepository;

class ProjectStockServiceTest {
    private final DesignPartsRepository partsRepository = mock(DesignPartsRepository.class);
    private final ProjectStockItemRepository stockRepository = mock(ProjectStockItemRepository.class);
    private final ProjectRepository projectRepository = mock(ProjectRepository.class);
    private final AuthAuditService auditService = mock(AuthAuditService.class);
    private final ProjectStockService service = new ProjectStockService(
            partsRepository, stockRepository, projectRepository, auditService);
    private final Authentication storeUser = UsernamePasswordAuthenticationToken.authenticated(
            "store@example.com", "token", java.util.List.of());

    private DesignParts part;

    @BeforeEach
    void setUp() {
        Projects project = new Projects();
        ReflectionTestUtils.setField(project, "id", 7L);
        DesignMainAssembly assembly = new DesignMainAssembly();
        assembly.setProject(project);
        assembly.setAssemblyNumber("MAIN-7");
        assembly.setName("Main assembly");
        part = new DesignParts();
        part.setMainAssembly(assembly);
        part.setPartNumber("P-100");
        part.setPartName("Bearing");
        part.setQuantity(new BigDecimal("4.000"));
        part.setModeOfPurchase(ModeOfPurchase.STOCK);
        part.setPartStatus(PartStatus.AVAILABLE_IN_STOCK);
        ReflectionTestUtils.setField(part, "id", 31L);

        when(projectRepository.findById(7L)).thenReturn(Optional.of(project));
        when(partsRepository.findByIdAndMainAssemblyProjectId(31L, 7L)).thenReturn(Optional.of(part));
        when(partsRepository.findForUpdate(31L, 7L)).thenReturn(Optional.of(part));
        when(stockRepository.findByDesignPartId(31L)).thenReturn(Optional.empty());
        when(stockRepository.save(any(ProjectStockItem.class))).thenAnswer(invocation -> {
            ProjectStockItem item = invocation.getArgument(0);
            ReflectionTestUtils.setField(item, "id", 72L);
            return item;
        });
    }

    @Test
    void unavailableConfirmationReturnsPartToPurchaseAsReady() {
        var result = service.update(7L, 31L, new ProjectStockUpdateRequest(
                null, false, "The required quantity is not in stock", null), storeUser);

        assertEquals(AvailabilityStatus.UNAVAILABLE, result.availabilityStatus());
        assertEquals("The required quantity is not in stock", result.unavailabilityReason());
        assertEquals(ModeOfPurchase.PURCHASE, part.getModeOfPurchase());
        assertEquals(PartStatus.READY_TO_PURCHASE, part.getPartStatus());
        assertEquals("store@example.com", result.confirmedBy());
        assertEquals(72L, result.stockItemId());
        ArgumentCaptor<ProjectStockItem> savedItem = ArgumentCaptor.forClass(ProjectStockItem.class);
        verify(stockRepository).save(savedItem.capture());
        assertEquals(new BigDecimal("4.000"), savedItem.getValue().getRequiredQuantity());
        verify(partsRepository).save(part);
    }

    @Test
    void requiresAReasonWhenStockIsUnavailable() {
        assertThrows(IllegalArgumentException.class, () -> service.update(
                7L, 31L, new ProjectStockUpdateRequest(
                        null, false, " ", null), storeUser));
    }

    @Test
    void pendingPurchaseStoreCheckAppearsInProjectStockQueue() {
        part.setModeOfPurchase(ModeOfPurchase.PURCHASE);
        part.setPartStatus(PartStatus.READY_TO_PURCHASE);
        ProjectStockItem stockItem = new ProjectStockItem();
        stockItem.setDesignPart(part);
        ReflectionTestUtils.setField(stockItem, "id", 72L);
        when(partsRepository.findReadyForMode(
                7L, ModeOfPurchase.STOCK, PartStatus.AVAILABLE_IN_STOCK, false)).thenReturn(java.util.List.of());
        when(partsRepository.findReadyForMode(
                7L, ModeOfPurchase.PURCHASE, PartStatus.READY_TO_PURCHASE, true)).thenReturn(java.util.List.of(part));
        when(stockRepository.findByDesignPartIdIn(java.util.List.of(31L))).thenReturn(java.util.List.of(stockItem));

        var result = service.components(7L, storeUser);

        assertEquals(1, result.size());
        assertTrue(result.get(0).storeCheck());
        assertEquals(AvailabilityStatus.PENDING_CONFIRMATION, result.get(0).availabilityStatus());
    }

    @Test
    void availablePurchaseStoreCheckMovesPartIntoAssemblyEligibleStock() {
        part.setModeOfPurchase(ModeOfPurchase.PURCHASE);
        part.setPartStatus(PartStatus.READY_TO_PURCHASE);
        ProjectStockItem stockItem = new ProjectStockItem();
        stockItem.setDesignPart(part);
        stockItem.setRequiredQuantity(part.getQuantity());
        ReflectionTestUtils.setField(stockItem, "id", 72L);
        when(stockRepository.findByDesignPartId(31L)).thenReturn(Optional.of(stockItem));

        var result = service.update(
                7L, 31L, new ProjectStockUpdateRequest(null, true, null, 0L), storeUser);

        assertEquals(ModeOfPurchase.STOCK, part.getModeOfPurchase());
        assertEquals(PartStatus.AVAILABLE_IN_STOCK, part.getPartStatus());
        assertEquals(AvailabilityStatus.AVAILABLE, result.availabilityStatus());
        assertTrue(!result.storeCheck());
    }

    @Test
    void unavailablePurchaseStoreCheckReturnsPartToPurchaseWithoutChangingItsSource() {
        part.setModeOfPurchase(ModeOfPurchase.PURCHASE);
        part.setPartStatus(PartStatus.READY_TO_PURCHASE);
        ProjectStockItem stockItem = new ProjectStockItem();
        stockItem.setDesignPart(part);
        stockItem.setRequiredQuantity(part.getQuantity());
        ReflectionTestUtils.setField(stockItem, "id", 72L);
        when(stockRepository.findByDesignPartId(31L)).thenReturn(Optional.of(stockItem));

        var result = service.update(
                7L, 31L,
                new ProjectStockUpdateRequest(null, false, "Insufficient store quantity", 0L), storeUser);

        assertEquals(ModeOfPurchase.PURCHASE, part.getModeOfPurchase());
        assertEquals(PartStatus.READY_TO_PURCHASE, part.getPartStatus());
        assertEquals(AvailabilityStatus.UNAVAILABLE, result.availabilityStatus());
        assertTrue(result.storeCheck());
    }
}
