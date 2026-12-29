package com.nextfirst.plm.sourcing.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.nextfirst.plm.auth.service.AuthAuditService;
import com.nextfirst.plm.design.entity.DesignMainAssembly;
import com.nextfirst.plm.design.entity.DesignParts;
import com.nextfirst.plm.design.entity.ModeOfPurchase;
import com.nextfirst.plm.design.entity.PartStatus;
import com.nextfirst.plm.design.repository.DesignPartsRepository;
import com.nextfirst.plm.project.entity.Projects;
import com.nextfirst.plm.project.repository.ProjectRepository;
import com.nextfirst.plm.sourcing.entity.AvailabilityStatus;
import com.nextfirst.plm.sourcing.entity.ProjectStockItem;
import com.nextfirst.plm.sourcing.entity.StoreStatus;
import com.nextfirst.plm.sourcing.repository.ProjectStockItemRepository;
import com.nextfirst.plm.sourcing.repository.PurchaseComponentWorkflowRepository;
import com.nextfirst.plm.sourcing.repository.PurchaseOrderDocumentLineRepository;
import com.nextfirst.plm.supplier.repository.SupplierRepository;

class PurchaseComponentsServiceTest {
    @Test
    void purchaseQueueShowsPartsAlreadyAvailableInStock() {
        DesignPartsRepository parts = mock(DesignPartsRepository.class);
        PurchaseComponentWorkflowRepository workflows = mock(PurchaseComponentWorkflowRepository.class);
        ProjectRepository projects = mock(ProjectRepository.class);
        ProjectStockItemRepository stockItems = mock(ProjectStockItemRepository.class);
        Projects project = new Projects();
        ReflectionTestUtils.setField(project, "id", 7L);
        when(projects.findById(7L)).thenReturn(Optional.of(project));

        DesignMainAssembly assembly = mock(DesignMainAssembly.class);
        when(assembly.getAssemblyNumber()).thenReturn("MA-01");
        when(assembly.getName()).thenReturn("Main assembly");
        DesignParts storedPart = new DesignParts();
        storedPart.setMainAssembly(assembly);
        storedPart.setPartNumber("PART-101");
        storedPart.setPartName("Stored part");
        storedPart.setQuantity(BigDecimal.ONE);
        storedPart.setModeOfPurchase(ModeOfPurchase.STOCK);
        storedPart.setPartStatus(PartStatus.AVAILABLE_IN_STOCK);
        ReflectionTestUtils.setField(storedPart, "id", 101L);
        when(parts.findReadyForMode(7L, ModeOfPurchase.PURCHASE, PartStatus.READY_TO_PURCHASE, true))
                .thenReturn(List.of());
        when(parts.findReadyForMode(7L, ModeOfPurchase.STOCK, PartStatus.AVAILABLE_IN_STOCK, false))
                .thenReturn(List.of(storedPart));
        ProjectStockItem stockItem = new ProjectStockItem();
        stockItem.setDesignPart(storedPart);
        stockItem.setAvailabilityStatus(AvailabilityStatus.AVAILABLE);
        when(stockItems.findByDesignPartIdIn(List.of(101L))).thenReturn(List.of(stockItem));

        PurchaseComponentsService service = new PurchaseComponentsService(
                parts,
                workflows,
                projects,
                mock(AuthAuditService.class),
                new SupplierSelectionResolver(mock(SupplierRepository.class)),
                stockItems,
                mock(PurchaseOrderDocumentLineRepository.class));

        var result = service.components(7L, null);

        assertEquals(1, result.size());
        assertEquals(101L, result.get(0).designPartId());
        assertEquals(StoreStatus.AVAILABLE, result.get(0).storeStatus());
    }
}
