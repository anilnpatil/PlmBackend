package com.nextfirst.plm.electrical.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.util.ReflectionTestUtils;

import com.nextfirst.plm.assembly.entity.AssemblyStatus;
import com.nextfirst.plm.auth.service.AuthAuditService;
import com.nextfirst.plm.electrical.entity.ElectricalAssembly;
import com.nextfirst.plm.electrical.entity.ElectricalAssemblyWorkflow;
import com.nextfirst.plm.electrical.entity.ElectricalModeOfPurchase;
import com.nextfirst.plm.electrical.entity.ElectricalPart;
import com.nextfirst.plm.electrical.entity.ElectricalPartStatus;
import com.nextfirst.plm.electrical.entity.ElectricalProcurementWorkflow;
import com.nextfirst.plm.electrical.entity.ElectricalStockItem;
import com.nextfirst.plm.electrical.repository.ElectricalAssemblyWorkflowRepository;
import com.nextfirst.plm.electrical.repository.ElectricalPartRepository;
import com.nextfirst.plm.electrical.repository.ElectricalProcurementWorkflowRepository;
import com.nextfirst.plm.electrical.repository.ElectricalStockItemRepository;
import com.nextfirst.plm.project.entity.Projects;
import com.nextfirst.plm.project.repository.ProjectRepository;
import com.nextfirst.plm.sourcing.dto.ProcurementWorkflowRequest;
import com.nextfirst.plm.sourcing.dto.ProjectStockUpdateRequest;
import com.nextfirst.plm.sourcing.entity.AvailabilityStatus;
import com.nextfirst.plm.sourcing.entity.PartReceivedStatus;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderStatus;
import com.nextfirst.plm.sourcing.entity.QualityStatus;
import com.nextfirst.plm.sourcing.entity.QuotationStatus;
import com.nextfirst.plm.sourcing.repository.PurchaseOrderDocumentLineRepository;
import com.nextfirst.plm.sourcing.entity.StoreStatus;
import com.nextfirst.plm.sourcing.service.SupplierSelectionResolver;
import com.nextfirst.plm.supplier.entity.Supplier;
import com.nextfirst.plm.supplier.entity.SupplierServiceType;
import com.nextfirst.plm.supplier.repository.SupplierRepository;

class ElectricalWorkflowServiceTest {
    private final ElectricalPartRepository partRepository = mock(ElectricalPartRepository.class);
    private final ElectricalProcurementWorkflowRepository procurementRepository =
            mock(ElectricalProcurementWorkflowRepository.class);
    private final ElectricalStockItemRepository stockRepository = mock(ElectricalStockItemRepository.class);
    private final ElectricalAssemblyWorkflowRepository assemblyWorkflowRepository =
            mock(ElectricalAssemblyWorkflowRepository.class);
    private final ProjectRepository projectRepository = mock(ProjectRepository.class);
    private final AuthAuditService auditService = mock(AuthAuditService.class);
    private final PurchaseOrderDocumentLineRepository purchaseOrderLineRepository =
            mock(PurchaseOrderDocumentLineRepository.class);
    private final SupplierRepository supplierRepository = mock(SupplierRepository.class);
    private final ElectricalWorkflowService service = new ElectricalWorkflowService(
            partRepository,
            procurementRepository,
            stockRepository,
            assemblyWorkflowRepository,
            projectRepository,
            auditService,
            new SupplierSelectionResolver(supplierRepository),
            purchaseOrderLineRepository);

    private Projects project;
    private ElectricalAssembly assembly;
    private ElectricalPart part;

    @BeforeEach
    void setUp() {
        project = new Projects();
        ReflectionTestUtils.setField(project, "id", 7L);
        assembly = new ElectricalAssembly();
        assembly.setProject(project);
        assembly.setAssemblyNumber("EA-01");
        assembly.setName("Control cabinet");
        ReflectionTestUtils.setField(assembly, "id", 10L);
        part = new ElectricalPart();
        part.setAssembly(assembly);
        part.setPartNumber("EL-31");
        part.setPartName("Pressure sensor");
        part.setQuantity(new BigDecimal("2.000"));
        part.setModeOfPurchase(ElectricalModeOfPurchase.PURCHASE);
        part.setPartStatus(ElectricalPartStatus.READY_TO_PURCHASE);
        ReflectionTestUtils.setField(part, "id", 31L);
        when(projectRepository.findById(7L)).thenReturn(Optional.of(project));
        when(partRepository.findForUpdate(31L, 7L)).thenReturn(Optional.of(part));
    }

    @Test
    void purchaseQueueContainsOnlyPartsReadyForElectricalPurchase() {
        when(partRepository.findReadyForMode(
                7L, ElectricalModeOfPurchase.PURCHASE, ElectricalPartStatus.READY_TO_PURCHASE))
                .thenReturn(List.of(part));

        var result = service.purchaseComponents(7L, null);

        assertEquals(1, result.size());
        assertEquals(31L, result.get(0).electricalPartId());
        assertEquals("EA-01", result.get(0).mainAssemblyNumber());
        assertNull(result.get(0).workflowId());
    }

    @Test
    void purchaseQueueShowsPartsAlreadyAvailableInStock() {
        ElectricalPart stockPart = new ElectricalPart();
        stockPart.setAssembly(assembly);
        stockPart.setPartNumber("EL-32");
        stockPart.setPartName("Stored sensor");
        stockPart.setQuantity(BigDecimal.ONE);
        stockPart.setModeOfPurchase(ElectricalModeOfPurchase.STOCK);
        stockPart.setPartStatus(ElectricalPartStatus.AVAILABLE_IN_STOCK);
        ReflectionTestUtils.setField(stockPart, "id", 32L);
        ElectricalStockItem stockItem = new ElectricalStockItem();
        stockItem.setElectricalPart(stockPart);
        stockItem.setAvailabilityStatus(AvailabilityStatus.AVAILABLE);
        when(partRepository.findReadyForMode(
                7L, ElectricalModeOfPurchase.PURCHASE, ElectricalPartStatus.READY_TO_PURCHASE))
                .thenReturn(List.of());
        when(partRepository.findReadyForMode(
                7L, ElectricalModeOfPurchase.STOCK, ElectricalPartStatus.AVAILABLE_IN_STOCK))
                .thenReturn(List.of(stockPart));
        when(stockRepository.findByElectricalPartIdIn(List.of(32L))).thenReturn(List.of(stockItem));

        var result = service.purchaseComponents(7L, null);

        assertEquals(1, result.size());
        assertEquals(32L, result.get(0).electricalPartId());
        assertEquals(StoreStatus.AVAILABLE, result.get(0).storeStatus());
    }

    @Test
    void assemblyComponentsIncludeTheStoredPartReceivingDate() {
        when(partRepository.findReadyForAssembly(
                7L,
                ElectricalPartStatus.READY_TO_PURCHASE,
                ElectricalModeOfPurchase.PURCHASE,
                PartReceivedStatus.RECEIVED,
                QualityStatus.OK,
                ElectricalModeOfPurchase.MANUFACTURE,
                ElectricalModeOfPurchase.STOCK,
                AvailabilityStatus.AVAILABLE,
                ElectricalPartStatus.AVAILABLE_IN_STOCK))
                .thenReturn(List.of(part));
        when(assemblyWorkflowRepository.findByElectricalPartIdIn(List.of(31L))).thenReturn(List.of());
        ElectricalProcurementWorkflow workflow = new ElectricalProcurementWorkflow();
        workflow.setElectricalPart(part);
        workflow.setWorkflowType(ElectricalModeOfPurchase.PURCHASE);
        workflow.setPartReceivingDate(java.time.LocalDate.of(2026, 12, 10));
        when(procurementRepository.findByElectricalPartIdInAndWorkflowType(
                List.of(31L), ElectricalModeOfPurchase.PURCHASE)).thenReturn(List.of(workflow));
        when(procurementRepository.findByElectricalPartIdInAndWorkflowType(
                List.of(31L), ElectricalModeOfPurchase.MANUFACTURE)).thenReturn(List.of());

        var result = service.assemblyComponents(7L, null);

        assertEquals(java.time.LocalDate.of(2026, 12, 10), result.get(0).partReceivingDate());
    }

    @Test
    void purchaseWorkflowUpdatesAreStoredAgainstElectricalParts() {
        when(partRepository.findByIdAndAssemblyProjectId(31L, 7L)).thenReturn(Optional.of(part));
        when(procurementRepository.findByElectricalPartIdAndWorkflowType(
                31L, ElectricalModeOfPurchase.PURCHASE)).thenReturn(Optional.empty());
        when(procurementRepository.save(any(ElectricalProcurementWorkflow.class))).thenAnswer(invocation -> {
            ElectricalProcurementWorkflow workflow = invocation.getArgument(0);
            ReflectionTestUtils.setField(workflow, "id", 91L);
            return workflow;
        });
        ProcurementWorkflowRequest request = new ProcurementWorkflowRequest(
                null, null, QuotationStatus.NOT_REQUESTED, "QUOTE-2026-001", null, null,
                new BigDecimal("20.00"), new BigDecimal("12.50"), new BigDecimal("999.00"),
                PurchaseOrderStatus.NOT_RELEASED, null, null);

        var result = service.updatePurchaseComponent(7L, 31L, request, null);

        assertEquals(31L, result.electricalPartId());
        assertEquals(91L, result.workflowId());
        assertEquals("INR", result.currencyCode());
        assertEquals("QUOTE-2026-001", result.quotationNumber());
        assertEquals(new BigDecimal("20.00"), result.quotationPrice());
        assertEquals(new BigDecimal("12.50"), result.negotiationPrice());
        assertEquals(new BigDecimal("25.00"), result.finalPrice());
        verify(auditService).record(
                "ELECTRICAL_PURCHASE_WORKFLOW_CREATED", "ELECTRICAL_PROCUREMENT_WORKFLOW", 91L, "EL-31");
    }

    @Test
    void procurementWorkflowCannotChangeElectricalPartQuantity() {
        when(partRepository.findByIdAndAssemblyProjectId(31L, 7L)).thenReturn(Optional.of(part));
        when(procurementRepository.findByElectricalPartIdAndWorkflowType(
                31L, ElectricalModeOfPurchase.PURCHASE)).thenReturn(Optional.empty());
        when(procurementRepository.save(any(ElectricalProcurementWorkflow.class))).thenAnswer(invocation -> {
            ElectricalProcurementWorkflow workflow = invocation.getArgument(0);
            ReflectionTestUtils.setField(workflow, "id", 94L);
            return workflow;
        });
        ProcurementWorkflowRequest request = new ProcurementWorkflowRequest(
                new BigDecimal("99.000"), null, null, QuotationStatus.NOT_REQUESTED, null, null, null,
                null, null, null, PurchaseOrderStatus.NOT_RELEASED, null, null);

        var result = service.updatePurchaseComponent(7L, 31L, request, null);

        assertEquals(new BigDecimal("2.000"), part.getQuantity());
        assertEquals(new BigDecimal("2.000"), result.quantity());
    }

    @Test
    void manufacturingWorkflowCalculatesFinalPriceFromNegotiatedUnitPriceAndQuantity() {
        part.setModeOfPurchase(ElectricalModeOfPurchase.MANUFACTURE);
        when(partRepository.findByIdAndAssemblyProjectId(31L, 7L)).thenReturn(Optional.of(part));
        when(procurementRepository.findByElectricalPartIdAndWorkflowType(
                31L, ElectricalModeOfPurchase.MANUFACTURE)).thenReturn(Optional.empty());
        when(procurementRepository.save(any(ElectricalProcurementWorkflow.class))).thenAnswer(invocation -> {
            ElectricalProcurementWorkflow workflow = invocation.getArgument(0);
            ReflectionTestUtils.setField(workflow, "id", 93L);
            return workflow;
        });
        Supplier supplier = new Supplier();
        ReflectionTestUtils.setField(supplier, "id", 52L);
        supplier.setServiceTypes(Set.of(SupplierServiceType.MANUFACTURING));
        when(supplierRepository.findById(52L)).thenReturn(Optional.of(supplier));
        ProcurementWorkflowRequest request = new ProcurementWorkflowRequest(
                52L, null, QuotationStatus.RECEIVED, "M-QUOTE-01",
                java.time.LocalDate.of(2026, 12, 10), java.time.LocalDate.of(2026, 12, 11),
                new BigDecimal("14.00"), new BigDecimal("12.50"), new BigDecimal("999.00"),
                PurchaseOrderStatus.NOT_RELEASED, null, null);

        var result = service.updateManufacturingComponent(7L, 31L, request, null);

        assertEquals(new BigDecimal("25.00"), result.finalPrice());
        verify(auditService).record(
                "ELECTRICAL_MANUFACTURING_WORKFLOW_CREATED",
                "ELECTRICAL_PROCUREMENT_WORKFLOW", 93L, "EL-31");
    }

    @Test
    void purchaseWorkflowUpdateDoesNotOverwriteReceivingOrQualityProgress() {
        ElectricalProcurementWorkflow workflow = new ElectricalProcurementWorkflow();
        workflow.setElectricalPart(part);
        workflow.setWorkflowType(ElectricalModeOfPurchase.PURCHASE);
        workflow.setPartReceivedStatus(PartReceivedStatus.RECEIVED);
        workflow.setPartReceivingDate(java.time.LocalDate.of(2026, 12, 10));
        workflow.setQualityStatus(QualityStatus.OK);
        when(partRepository.findByIdAndAssemblyProjectId(31L, 7L)).thenReturn(Optional.of(part));
        when(procurementRepository.findByElectricalPartIdAndWorkflowType(
                31L, ElectricalModeOfPurchase.PURCHASE)).thenReturn(Optional.of(workflow));
        when(procurementRepository.save(workflow)).thenReturn(workflow);
        ProcurementWorkflowRequest request = new ProcurementWorkflowRequest(
                null, null, QuotationStatus.NOT_REQUESTED, null, null, null, null, null, null,
                PurchaseOrderStatus.NOT_RELEASED, null, null);

        var result = service.updatePurchaseComponent(7L, 31L, request, null);

        assertEquals(PartReceivedStatus.RECEIVED, result.partReceivedStatus());
        assertEquals(java.time.LocalDate.of(2026, 12, 10), result.partReceivingDate());
        assertEquals(QualityStatus.OK, result.qualityStatus());
    }

    @Test
    void manufacturingQueueUsesElectricalManufactureMode() {
        part.setModeOfPurchase(ElectricalModeOfPurchase.MANUFACTURE);
        when(partRepository.findReadyForMode(
                7L, ElectricalModeOfPurchase.MANUFACTURE, ElectricalPartStatus.READY_TO_PURCHASE))
                .thenReturn(List.of(part));

        var result = service.manufacturingComponents(7L, null);

        assertEquals(1, result.size());
        assertEquals(31L, result.get(0).electricalPartId());
        verify(partRepository).findReadyForMode(
                7L, ElectricalModeOfPurchase.MANUFACTURE, ElectricalPartStatus.READY_TO_PURCHASE);
    }

    @Test
    void stockUpdatesPersistElectricalAvailabilityAndWeight() {
        part.setModeOfPurchase(ElectricalModeOfPurchase.STOCK);
        part.setPartStatus(ElectricalPartStatus.AVAILABLE_IN_STOCK);
        when(partRepository.findByIdAndAssemblyProjectId(31L, 7L)).thenReturn(Optional.of(part));
        when(stockRepository.findByElectricalPartId(31L)).thenReturn(Optional.empty());
        when(stockRepository.save(any(ElectricalStockItem.class))).thenAnswer(invocation -> {
            ElectricalStockItem item = invocation.getArgument(0);
            ReflectionTestUtils.setField(item, "id", 72L);
            return item;
        });

        var result = service.updateStock(
                7L, 31L, new ProjectStockUpdateRequest(
                        new BigDecimal("3.500"), true, null, null),
                UsernamePasswordAuthenticationToken.authenticated("store@example.com", "token", List.of()));

        assertEquals(31L, result.electricalPartId());
        assertEquals(new BigDecimal("3.500"), result.totalWeightKg());
        assertEquals(AvailabilityStatus.AVAILABLE, result.availabilityStatus());
        verify(auditService).record(
                "ELECTRICAL_STOCK_ITEM_CREATED", "ELECTRICAL_STOCK_ITEM", 72L,
                "EL-31: AVAILABLE");
    }

    @Test
    void purchaseStoreCheckCreatesPendingElectricalStockQueueItem() {
        when(stockRepository.findByElectricalPartId(31L)).thenReturn(Optional.empty());
        when(stockRepository.save(any(ElectricalStockItem.class))).thenAnswer(invocation -> {
            ElectricalStockItem item = invocation.getArgument(0);
            ReflectionTestUtils.setField(item, "id", 73L);
            return item;
        });

        var result = service.requestPurchaseStoreCheck(7L, 31L, null);

        assertEquals(StoreStatus.PENDING, result.storeStatus());
        assertEquals(ElectricalModeOfPurchase.PURCHASE, part.getModeOfPurchase());
        verify(auditService).record(
                "ELECTRICAL_PURCHASE_STORE_CHECK_REQUESTED", "ELECTRICAL_STOCK_ITEM", 73L, "EL-31");
    }

    @Test
    void availablePurchaseStoreCheckMakesElectricalPartAssemblyEligible() {
        ElectricalStockItem stockItem = new ElectricalStockItem();
        stockItem.setElectricalPart(part);
        stockItem.setRequiredQuantity(part.getQuantity());
        ReflectionTestUtils.setField(stockItem, "id", 74L);
        when(stockRepository.findByElectricalPartId(31L)).thenReturn(Optional.of(stockItem));
        when(stockRepository.save(any(ElectricalStockItem.class))).thenReturn(stockItem);

        var result = service.updateStock(
                7L, 31L, new ProjectStockUpdateRequest(null, true, null, 0L),
                UsernamePasswordAuthenticationToken.authenticated("store@example.com", "token", List.of()));

        assertEquals(ElectricalModeOfPurchase.STOCK, part.getModeOfPurchase());
        assertEquals(ElectricalPartStatus.AVAILABLE_IN_STOCK, part.getPartStatus());
        assertEquals(AvailabilityStatus.AVAILABLE, result.availabilityStatus());
        assertEquals(false, result.storeCheck());
    }

    @Test
    void unavailableElectricalStockReturnsPartToPurchaseAsReady() {
        part.setModeOfPurchase(ElectricalModeOfPurchase.STOCK);
        part.setPartStatus(ElectricalPartStatus.AVAILABLE_IN_STOCK);
        when(partRepository.findByIdAndAssemblyProjectId(31L, 7L)).thenReturn(Optional.of(part));
        when(stockRepository.findByElectricalPartId(31L)).thenReturn(Optional.empty());
        when(stockRepository.save(any(ElectricalStockItem.class))).thenAnswer(invocation -> {
            ElectricalStockItem item = invocation.getArgument(0);
            ReflectionTestUtils.setField(item, "id", 72L);
            return item;
        });

        var result = service.updateStock(
                7L, 31L, new ProjectStockUpdateRequest(
                        null, false, "The required quantity is not in stock", null),
                UsernamePasswordAuthenticationToken.authenticated("store@example.com", "token", List.of()));

        assertEquals(AvailabilityStatus.UNAVAILABLE, result.availabilityStatus());
        assertEquals(ElectricalModeOfPurchase.PURCHASE, part.getModeOfPurchase());
        assertEquals(ElectricalPartStatus.READY_TO_PURCHASE, part.getPartStatus());
        verify(partRepository).save(part);
    }

    @Test
    void electricalStockRequiresReasonWhenUnavailable() {
        part.setModeOfPurchase(ElectricalModeOfPurchase.STOCK);
        part.setPartStatus(ElectricalPartStatus.AVAILABLE_IN_STOCK);
        when(partRepository.findByIdAndAssemblyProjectId(31L, 7L)).thenReturn(Optional.of(part));
        when(stockRepository.findByElectricalPartId(31L)).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class, () -> service.updateStock(
                7L, 31L, new ProjectStockUpdateRequest(
                        null, false, " ", null),
                UsernamePasswordAuthenticationToken.authenticated("store@example.com", "token", List.of())));
    }

    @Test
    void assemblyCanStartOnlyForPartsReturnedByElectricalEligibilityQuery() {
        when(partRepository.findReadyForAssembly(
                eq(7L),
                eq(31L),
                eq(ElectricalPartStatus.READY_TO_PURCHASE),
                eq(ElectricalModeOfPurchase.PURCHASE),
                eq(PartReceivedStatus.RECEIVED),
                eq(QualityStatus.OK),
                eq(ElectricalModeOfPurchase.MANUFACTURE),
                eq(ElectricalModeOfPurchase.STOCK),
                eq(AvailabilityStatus.AVAILABLE),
                eq(ElectricalPartStatus.AVAILABLE_IN_STOCK)))
                .thenReturn(Optional.of(part));
        when(assemblyWorkflowRepository.findByElectricalPartId(31L)).thenReturn(Optional.empty());
        when(assemblyWorkflowRepository.save(any(ElectricalAssemblyWorkflow.class))).thenAnswer(invocation -> {
            ElectricalAssemblyWorkflow workflow = invocation.getArgument(0);
            ReflectionTestUtils.setField(workflow, "id", 81L);
            return workflow;
        });

        var result = service.startAssembly(7L, 31L, null);

        assertEquals(AssemblyStatus.IN_PROGRESS, result.assemblyStatus());
        assertEquals("EL-31", result.partNumber());
        verify(auditService).record(
                "ELECTRICAL_ASSEMBLY_WORKFLOW_STARTED", "ELECTRICAL_ASSEMBLY_WORKFLOW", 81L, "EL-31");
    }
}
