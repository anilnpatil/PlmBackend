package com.nextfirst.plm.sourcing.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.security.core.Authentication;
import org.springframework.test.util.ReflectionTestUtils;

import com.nextfirst.plm.auth.service.AuthAuditService;
import com.nextfirst.plm.auth.service.AuthorizationService;
import com.nextfirst.plm.design.entity.DesignParts;
import com.nextfirst.plm.design.entity.ModeOfPurchase;
import com.nextfirst.plm.design.entity.PartStatus;
import com.nextfirst.plm.design.repository.DesignPartsRepository;
import com.nextfirst.plm.electrical.entity.ElectricalModeOfPurchase;
import com.nextfirst.plm.electrical.entity.ElectricalPart;
import com.nextfirst.plm.electrical.entity.ElectricalPartStatus;
import com.nextfirst.plm.electrical.entity.ElectricalProcurementWorkflow;
import com.nextfirst.plm.electrical.repository.ElectricalPartRepository;
import com.nextfirst.plm.electrical.repository.ElectricalProcurementWorkflowRepository;
import com.nextfirst.plm.project.entity.Projects;
import com.nextfirst.plm.project.repository.ProjectRepository;
import com.nextfirst.plm.sourcing.dto.PurchaseOrderCreateRequest;
import com.nextfirst.plm.sourcing.entity.ManufacturingComponentWorkflow;
import com.nextfirst.plm.sourcing.entity.PurchaseComponentWorkflow;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderDiscipline;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderDocument;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderDocumentStatus;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderFlow;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderStatus;
import com.nextfirst.plm.sourcing.entity.QuotationStatus;
import com.nextfirst.plm.sourcing.entity.AvailabilityStatus;
import com.nextfirst.plm.sourcing.entity.ProjectStockItem;
import com.nextfirst.plm.sourcing.repository.ManufacturingComponentWorkflowRepository;
import com.nextfirst.plm.sourcing.repository.PurchaseComponentWorkflowRepository;
import com.nextfirst.plm.sourcing.repository.PurchaseOrderDocumentLineRepository;
import com.nextfirst.plm.sourcing.repository.PurchaseOrderDocumentRepository;
import com.nextfirst.plm.sourcing.repository.ProjectStockItemRepository;
import com.nextfirst.plm.electrical.repository.ElectricalStockItemRepository;
import com.nextfirst.plm.supplier.entity.Supplier;

class PurchaseOrderServiceTest {
    @Test
    void preventsPurchaseOrderDraftCreationWhileStoreCheckIsPending(@TempDir Path storageRoot) {
        ProjectRepository projects = mock(ProjectRepository.class);
        DesignPartsRepository parts = mock(DesignPartsRepository.class);
        PurchaseComponentWorkflowRepository workflows = mock(PurchaseComponentWorkflowRepository.class);
        ManufacturingComponentWorkflowRepository manufacturingWorkflows =
                mock(ManufacturingComponentWorkflowRepository.class);
        ElectricalPartRepository electricalParts = mock(ElectricalPartRepository.class);
        ElectricalProcurementWorkflowRepository electricalWorkflows =
                mock(ElectricalProcurementWorkflowRepository.class);
        PurchaseOrderDocumentRepository documents = mock(PurchaseOrderDocumentRepository.class);
        PurchaseOrderDocumentLineRepository lines = mock(PurchaseOrderDocumentLineRepository.class);
        ProjectStockItemRepository stockItems = mock(ProjectStockItemRepository.class);
        AuthorizationService authorizationService = mock(AuthorizationService.class);
        Projects project = new Projects();
        ReflectionTestUtils.setField(project, "id", 7L);
        when(projects.findById(7L)).thenReturn(Optional.of(project));
        when(authorizationService.hasProjectPermission(any(), eq(7L),
                eq("PURCHASE_COMPONENTS_UPDATE"), eq("PURCHASE"))).thenReturn(true);
        DesignParts part = new DesignParts();
        part.setPartNumber("PART-101");
        part.setPartName("Assembly part");
        part.setQuantity(new BigDecimal("2.000"));
        part.setModeOfPurchase(ModeOfPurchase.PURCHASE);
        part.setPartStatus(PartStatus.READY_TO_PURCHASE);
        when(parts.findForUpdate(101L, 7L)).thenReturn(Optional.of(part));
        when(lines.existsByComponentTypeAndComponentId("MECHANICAL", 101L)).thenReturn(false);
        ProjectStockItem stockItem = new ProjectStockItem();
        stockItem.setAvailabilityStatus(AvailabilityStatus.PENDING_CONFIRMATION);
        when(stockItems.findByDesignPartId(101L)).thenReturn(Optional.of(stockItem));
        PurchaseOrderService service = new PurchaseOrderService(
                projects, parts, workflows, manufacturingWorkflows, electricalParts, electricalWorkflows,
                documents, lines, stockItems, mock(ElectricalStockItemRepository.class),
                mock(PurchaseOrderPdfGenerator.class), mock(AuthAuditService.class), authorizationService,
                storageRoot.toString());

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.createDrafts(
                        7L, PurchaseOrderDiscipline.MECHANICAL, PurchaseOrderFlow.PURCHASE,
                        request(101L), authentication()));

        assertTrue(error.getMessage().contains("pending store check"));
    }

    @Test
    void preventsPurchaseOrderDraftCreationForPartsAlreadyAvailableInStore(@TempDir Path storageRoot) {
        ProjectRepository projects = mock(ProjectRepository.class);
        DesignPartsRepository parts = mock(DesignPartsRepository.class);
        PurchaseComponentWorkflowRepository workflows = mock(PurchaseComponentWorkflowRepository.class);
        ManufacturingComponentWorkflowRepository manufacturingWorkflows =
                mock(ManufacturingComponentWorkflowRepository.class);
        ElectricalPartRepository electricalParts = mock(ElectricalPartRepository.class);
        ElectricalProcurementWorkflowRepository electricalWorkflows =
                mock(ElectricalProcurementWorkflowRepository.class);
        PurchaseOrderDocumentRepository documents = mock(PurchaseOrderDocumentRepository.class);
        PurchaseOrderDocumentLineRepository lines = mock(PurchaseOrderDocumentLineRepository.class);
        ProjectStockItemRepository stockItems = mock(ProjectStockItemRepository.class);
        AuthorizationService authorizationService = mock(AuthorizationService.class);
        Projects project = new Projects();
        ReflectionTestUtils.setField(project, "id", 7L);
        when(projects.findById(7L)).thenReturn(Optional.of(project));
        when(authorizationService.hasProjectPermission(any(), eq(7L),
                eq("PURCHASE_COMPONENTS_UPDATE"), eq("PURCHASE"))).thenReturn(true);
        DesignParts part = new DesignParts();
        part.setPartNumber("PART-101");
        part.setPartName("Assembly part");
        part.setQuantity(new BigDecimal("2.000"));
        part.setModeOfPurchase(ModeOfPurchase.STOCK);
        part.setPartStatus(PartStatus.AVAILABLE_IN_STOCK);
        when(parts.findForUpdate(101L, 7L)).thenReturn(Optional.of(part));
        when(lines.existsByComponentTypeAndComponentId("MECHANICAL", 101L)).thenReturn(false);
        ProjectStockItem stockItem = new ProjectStockItem();
        stockItem.setAvailabilityStatus(AvailabilityStatus.AVAILABLE);
        when(stockItems.findByDesignPartId(101L)).thenReturn(Optional.of(stockItem));
        PurchaseOrderService service = new PurchaseOrderService(
                projects, parts, workflows, manufacturingWorkflows, electricalParts, electricalWorkflows,
                documents, lines, stockItems, mock(ElectricalStockItemRepository.class),
                mock(PurchaseOrderPdfGenerator.class), mock(AuthAuditService.class), authorizationService,
                storageRoot.toString());

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.createDrafts(
                        7L, PurchaseOrderDiscipline.MECHANICAL, PurchaseOrderFlow.PURCHASE,
                        request(101L), authentication()));

        assertTrue(error.getMessage().contains("already available in store"));
        verify(documents, never()).saveAndFlush(any(PurchaseOrderDocument.class));
    }

    @Test
    void preventsDraftCreationWhenSupplierProfileIsIncomplete(@TempDir Path storageRoot) {
        ProjectRepository projects = mock(ProjectRepository.class);
        DesignPartsRepository parts = mock(DesignPartsRepository.class);
        PurchaseComponentWorkflowRepository workflows = mock(PurchaseComponentWorkflowRepository.class);
        ManufacturingComponentWorkflowRepository manufacturingWorkflows =
                mock(ManufacturingComponentWorkflowRepository.class);
        ElectricalPartRepository electricalParts = mock(ElectricalPartRepository.class);
        ElectricalProcurementWorkflowRepository electricalWorkflows =
                mock(ElectricalProcurementWorkflowRepository.class);
        PurchaseOrderDocumentRepository documents = mock(PurchaseOrderDocumentRepository.class);
        PurchaseOrderDocumentLineRepository lines = mock(PurchaseOrderDocumentLineRepository.class);
        AuthAuditService auditService = mock(AuthAuditService.class);
        AuthorizationService authorizationService = mock(AuthorizationService.class);

        Projects project = new Projects();
        ReflectionTestUtils.setField(project, "id", 7L);
        when(projects.findById(7L)).thenReturn(Optional.of(project));
        when(authorizationService.hasProjectPermission(any(), eq(7L),
                eq("PURCHASE_COMPONENTS_UPDATE"), eq("PURCHASE"))).thenReturn(true);

        Supplier supplier = supplier(1L, "Incomplete Supplier");
        supplier.setPhone(null);
        supplier.setEmail(null);
        supplier.setGstin(null);
        DesignParts part = new DesignParts();
        part.setPartNumber("PART-101");
        part.setPartName("Assembly part");
        part.setQuantity(BigDecimal.ONE);
        part.setModeOfPurchase(ModeOfPurchase.PURCHASE);
        part.setPartStatus(PartStatus.READY_TO_PURCHASE);
        when(parts.findByIdAndMainAssemblyProjectId(101L, 7L)).thenReturn(Optional.of(part));
        when(parts.findForUpdate(101L, 7L)).thenReturn(Optional.of(part));

        PurchaseComponentWorkflow workflow = new PurchaseComponentWorkflow();
        workflow.setDesignPart(part);
        workflow.setSupplier(supplier);
        workflow.setQuotationStatus(QuotationStatus.RECEIVED);
        workflow.setQuotationNumber("QUOTE-101");
        workflow.setQuotationPrice(new BigDecimal("15.00"));
        workflow.setNegotiationPrice(new BigDecimal("12.50"));
        workflow.setPurchaseOrderStatus(PurchaseOrderStatus.NOT_RELEASED);
        when(workflows.findByDesignPartId(101L)).thenReturn(Optional.of(workflow));

        PurchaseOrderService service = new PurchaseOrderService(
                projects, parts, workflows, manufacturingWorkflows, electricalParts, electricalWorkflows, documents, lines,
                mock(ProjectStockItemRepository.class), mock(ElectricalStockItemRepository.class),
                mock(PurchaseOrderPdfGenerator.class), auditService, authorizationService, storageRoot.toString());
        Authentication authentication = mock(Authentication.class);
        when(authentication.getName()).thenReturn("buyer@example.com");
        PurchaseOrderCreateRequest request = new PurchaseOrderCreateRequest(
                List.of(101L), LocalDate.of(2026, 12, 14), Map.of(1L, "QUOTE-101"),
                Map.of(101L, "85381010"), "Before Dispatch", "", "Ex-Works", null, "NOS", "GST Applicable");

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.createDrafts(
                        7L, PurchaseOrderDiscipline.MECHANICAL, PurchaseOrderFlow.PURCHASE, request, authentication));

        assertTrue(error.getMessage().contains("phone, email, GSTIN/UIN"));
        verify(documents, never()).saveAndFlush(any(PurchaseOrderDocument.class));
    }

    @Test
    void createsAndStoresSeparateDraftPdfsForEachSupplier(@TempDir Path storageRoot) throws Exception {
        ProjectRepository projectRepository = mock(ProjectRepository.class);
        DesignPartsRepository designPartsRepository = mock(DesignPartsRepository.class);
        PurchaseComponentWorkflowRepository purchaseWorkflows = mock(PurchaseComponentWorkflowRepository.class);
        ManufacturingComponentWorkflowRepository manufacturingWorkflows =
                mock(ManufacturingComponentWorkflowRepository.class);
        ElectricalPartRepository electricalParts = mock(ElectricalPartRepository.class);
        ElectricalProcurementWorkflowRepository electricalWorkflows =
                mock(ElectricalProcurementWorkflowRepository.class);
        PurchaseOrderDocumentRepository documents = mock(PurchaseOrderDocumentRepository.class);
        PurchaseOrderDocumentLineRepository lines = mock(PurchaseOrderDocumentLineRepository.class);
        AuthAuditService auditService = mock(AuthAuditService.class);
        AuthorizationService authorizationService = mock(AuthorizationService.class);

        Projects project = new Projects();
        ReflectionTestUtils.setField(project, "id", 7L);
        project.setProjectNumber("600");
        project.setProjectName("Bearing Housing Assembly");
        when(projectRepository.findById(7L)).thenReturn(Optional.of(project));
        when(authorizationService.hasProjectPermission(any(), eq(7L),
                eq("PURCHASE_COMPONENTS_UPDATE"), eq("PURCHASE"))).thenReturn(true);

        Supplier firstSupplier = supplier(1L, "Supplier One");
        Supplier secondSupplier = supplier(2L, "Supplier Two");
        partAndWorkflow(101L, firstSupplier, project, designPartsRepository, purchaseWorkflows);
        partAndWorkflow(102L, secondSupplier, project, designPartsRepository, purchaseWorkflows);

        when(lines.existsByComponentTypeAndComponentId(eq("MECHANICAL"), any())).thenReturn(false);
        when(documents.nextOrderNumberSequence()).thenReturn(1L, 2L);
        when(documents.saveAndFlush(any(PurchaseOrderDocument.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        PurchaseOrderService service = new PurchaseOrderService(
                projectRepository,
                designPartsRepository,
                purchaseWorkflows,
                manufacturingWorkflows,
                electricalParts,
                electricalWorkflows,
                documents,
                lines,
                mock(ProjectStockItemRepository.class),
                mock(ElectricalStockItemRepository.class),
                new PurchaseOrderPdfGenerator(),
                auditService,
                authorizationService,
                storageRoot.toString());
        Authentication authentication = mock(Authentication.class);
        when(authentication.getName()).thenReturn("buyer@example.com");

        var saved = service.createDrafts(7L, PurchaseOrderDiscipline.MECHANICAL, PurchaseOrderFlow.PURCHASE,
                request(), authentication);

        assertEquals(2, saved.size());
        assertEquals(List.of("20260001", "20260002"), saved.stream().map(item -> item.poNumber()).toList());
        assertEquals(List.of("Supplier One", "Supplier Two"),
                saved.stream().map(item -> item.supplierName()).toList());

        ArgumentCaptor<PurchaseOrderDocument> captor = ArgumentCaptor.forClass(PurchaseOrderDocument.class);
        verify(documents, times(2)).saveAndFlush(captor.capture());
        for (PurchaseOrderDocument document : captor.getAllValues()) {
            assertTrue(Files.isRegularFile(Path.of(document.getStoragePath())));
            assertTrue(document.getStoragePath().contains("600" + java.io.File.separator + "MECHANICAL"));
            assertTrue(document.getStoragePath().contains("MECHANICAL"));
            assertTrue(document.getStoragePath().contains("PURCHASE"));
            assertEquals(PurchaseOrderCompanyDetails.INVOICE_TO, document.getInvoiceTo());
            assertEquals(PurchaseOrderCompanyDetails.DISPATCH_TO, document.getDispatchTo());
            assertEquals(document.getSupplier().getGstin(), document.getSupplierGstin());
        }
        PurchaseOrderDocument firstOrder = captor.getAllValues().stream()
                .filter(document -> document.getSupplier().getId().equals(firstSupplier.getId()))
                .findFirst().orElseThrow();
        assertEquals(new BigDecimal("2.000"), firstOrder.getLines().get(0).getQuantity());
    }

    @Test
    void releasesEveryPartInOneMechanicalManufacturingPurchaseOrder(@TempDir Path storageRoot) throws Exception {
        ProjectRepository projects = mock(ProjectRepository.class);
        DesignPartsRepository parts = mock(DesignPartsRepository.class);
        PurchaseComponentWorkflowRepository purchaseWorkflows = mock(PurchaseComponentWorkflowRepository.class);
        ManufacturingComponentWorkflowRepository manufacturingWorkflows =
                mock(ManufacturingComponentWorkflowRepository.class);
        ElectricalPartRepository electricalParts = mock(ElectricalPartRepository.class);
        ElectricalProcurementWorkflowRepository electricalWorkflows =
                mock(ElectricalProcurementWorkflowRepository.class);
        PurchaseOrderDocumentRepository documents = mock(PurchaseOrderDocumentRepository.class);
        PurchaseOrderDocumentLineRepository lines = mock(PurchaseOrderDocumentLineRepository.class);
        AuthAuditService auditService = mock(AuthAuditService.class);
        AuthorizationService authorizationService = mock(AuthorizationService.class);
        Projects project = project(projects);
        when(authorizationService.hasProjectPermission(any(), eq(7L),
                eq("MANUFACTURING_COMPONENTS_UPDATE"), eq("MANUFACTURING"))).thenReturn(true);

        Supplier supplier = supplier(1L, "Manufacturing Supplier");
        DesignParts part = new DesignParts();
        part.setPartNumber("MAN-101");
        part.setPartName("Manufactured component");
        part.setQuantity(new BigDecimal("2.000"));
        part.setModeOfPurchase(ModeOfPurchase.MANUFACTURE);
        part.setPartStatus(PartStatus.READY_TO_PURCHASE);
        when(parts.findByIdAndMainAssemblyProjectId(101L, project.getId())).thenReturn(Optional.of(part));
        when(parts.findForUpdate(101L, project.getId())).thenReturn(Optional.of(part));
        DesignParts secondPart = new DesignParts();
        secondPart.setPartNumber("MAN-102");
        secondPart.setPartName("Second manufactured component");
        secondPart.setQuantity(new BigDecimal("3.000"));
        secondPart.setModeOfPurchase(ModeOfPurchase.MANUFACTURE);
        secondPart.setPartStatus(PartStatus.READY_TO_PURCHASE);
        when(parts.findByIdAndMainAssemblyProjectId(102L, project.getId())).thenReturn(Optional.of(secondPart));
        when(parts.findForUpdate(102L, project.getId())).thenReturn(Optional.of(secondPart));

        ManufacturingComponentWorkflow workflow = manufacturingWorkflow(part, supplier);
        when(manufacturingWorkflows.findByDesignPartId(101L)).thenReturn(Optional.of(workflow));
        ManufacturingComponentWorkflow secondWorkflow = manufacturingWorkflow(secondPart, supplier);
        when(manufacturingWorkflows.findByDesignPartId(102L)).thenReturn(Optional.of(secondWorkflow));
        when(lines.existsByComponentTypeAndComponentId("MECHANICAL", 101L)).thenReturn(false);
        when(lines.existsByComponentTypeAndComponentId("MECHANICAL", 102L)).thenReturn(false);
        when(documents.nextOrderNumberSequence()).thenReturn(1L);
        assignSavedDocumentId(documents);

        PurchaseOrderService service = new PurchaseOrderService(
                projects, parts, purchaseWorkflows, manufacturingWorkflows, electricalParts, electricalWorkflows,
                documents, lines, mock(ProjectStockItemRepository.class), mock(ElectricalStockItemRepository.class),
                new PurchaseOrderPdfGenerator(), auditService, authorizationService,
                storageRoot.toString());
        Authentication authentication = authentication();

        var saved = service.createDrafts(
                7L, PurchaseOrderDiscipline.MECHANICAL, PurchaseOrderFlow.MANUFACTURING, request(), authentication);
        assertEquals(1, saved.size());
        assertEquals(PurchaseOrderFlow.MANUFACTURING, saved.get(0).workflowType());
        assertEquals("MECHANICAL", saved.get(0).discipline().name());
        assertEquals(2, saved.get(0).lineCount());

        PurchaseOrderDocument document = savedDocument(documents, lines);
        when(documents.findByIdAndProjectId(document.getId(), 7L)).thenReturn(Optional.of(document));
        when(documents.save(any(PurchaseOrderDocument.class))).thenAnswer(invocation -> invocation.getArgument(0));
        workflow.setPurchaseOrderStatus(PurchaseOrderStatus.RELEASED);

        var released = service.release(
                7L, document.getId(), PurchaseOrderDiscipline.MECHANICAL,
                PurchaseOrderFlow.MANUFACTURING, authentication);

        assertEquals(PurchaseOrderDocumentStatus.RELEASED, released.status());
        verify(manufacturingWorkflows).save(workflow);
        verify(manufacturingWorkflows).save(secondWorkflow);
        assertEquals(PurchaseOrderStatus.RELEASED, workflow.getPurchaseOrderStatus());
        assertEquals(PurchaseOrderStatus.RELEASED, secondWorkflow.getPurchaseOrderStatus());
        verify(purchaseWorkflows, never()).save(any());
    }

    @Test
    void createsAndReleasesElectricalManufacturingPurchaseOrder(@TempDir Path storageRoot) throws Exception {
        ProjectRepository projects = mock(ProjectRepository.class);
        DesignPartsRepository parts = mock(DesignPartsRepository.class);
        PurchaseComponentWorkflowRepository purchaseWorkflows = mock(PurchaseComponentWorkflowRepository.class);
        ManufacturingComponentWorkflowRepository manufacturingWorkflows =
                mock(ManufacturingComponentWorkflowRepository.class);
        ElectricalPartRepository electricalParts = mock(ElectricalPartRepository.class);
        ElectricalProcurementWorkflowRepository electricalWorkflows =
                mock(ElectricalProcurementWorkflowRepository.class);
        PurchaseOrderDocumentRepository documents = mock(PurchaseOrderDocumentRepository.class);
        PurchaseOrderDocumentLineRepository lines = mock(PurchaseOrderDocumentLineRepository.class);
        AuthAuditService auditService = mock(AuthAuditService.class);
        AuthorizationService authorizationService = mock(AuthorizationService.class);
        Projects project = project(projects);
        when(authorizationService.hasProjectPermission(any(), eq(7L),
                eq("MANUFACTURING_COMPONENTS_UPDATE"), eq("MANUFACTURING"))).thenReturn(true);

        Supplier supplier = supplier(1L, "Electrical Manufacturing Supplier");
        ElectricalPart part = new ElectricalPart();
        part.setPartNumber("EL-MAN-101");
        part.setPartName("Electrical manufactured component");
        part.setQuantity(new BigDecimal("2.000"));
        part.setModeOfPurchase(ElectricalModeOfPurchase.MANUFACTURE);
        part.setPartStatus(ElectricalPartStatus.READY_TO_PURCHASE);
        when(electricalParts.findByIdAndAssemblyProjectId(101L, project.getId())).thenReturn(Optional.of(part));
        when(electricalParts.findForUpdate(101L, project.getId())).thenReturn(Optional.of(part));

        ElectricalProcurementWorkflow workflow = electricalManufacturingWorkflow(part, supplier);
        when(electricalWorkflows.findByElectricalPartIdAndWorkflowType(
                101L, ElectricalModeOfPurchase.MANUFACTURE)).thenReturn(Optional.of(workflow));
        when(lines.existsByComponentTypeAndComponentId("ELECTRICAL", 101L)).thenReturn(false);
        when(documents.nextOrderNumberSequence()).thenReturn(1L);
        assignSavedDocumentId(documents);

        PurchaseOrderService service = new PurchaseOrderService(
                projects, parts, purchaseWorkflows, manufacturingWorkflows, electricalParts, electricalWorkflows,
                documents, lines, mock(ProjectStockItemRepository.class), mock(ElectricalStockItemRepository.class),
                new PurchaseOrderPdfGenerator(), auditService, authorizationService,
                storageRoot.toString());
        Authentication authentication = authentication();

        var saved = service.createDrafts(
                7L, PurchaseOrderDiscipline.ELECTRICAL, PurchaseOrderFlow.MANUFACTURING,
                request(101L), authentication);
        assertEquals(PurchaseOrderFlow.MANUFACTURING, saved.get(0).workflowType());
        assertEquals("ELECTRICAL", saved.get(0).discipline().name());

        PurchaseOrderDocument document = savedDocument(documents, lines);
        when(documents.findByIdAndProjectId(document.getId(), 7L)).thenReturn(Optional.of(document));
        when(documents.save(any(PurchaseOrderDocument.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var released = service.release(
                7L, document.getId(), PurchaseOrderDiscipline.ELECTRICAL,
                PurchaseOrderFlow.MANUFACTURING, authentication);

        assertEquals(PurchaseOrderDocumentStatus.RELEASED, released.status());
        verify(electricalWorkflows).save(workflow);
        verify(purchaseWorkflows, never()).save(any());
    }

    private Projects project(ProjectRepository projectRepository) {
        Projects project = new Projects();
        ReflectionTestUtils.setField(project, "id", 7L);
        project.setProjectNumber("600");
        project.setProjectName("Bearing Housing Assembly");
        when(projectRepository.findById(7L)).thenReturn(Optional.of(project));
        return project;
    }

    private ManufacturingComponentWorkflow manufacturingWorkflow(DesignParts part, Supplier supplier) {
        ManufacturingComponentWorkflow workflow = new ManufacturingComponentWorkflow();
        workflow.setDesignPart(part);
        workflow.setSupplier(supplier);
        workflow.setQuotationStatus(QuotationStatus.RECEIVED);
        workflow.setQuotationNumber("MAN-QUOTE-101");
        workflow.setQuotationPrice(new BigDecimal("15.00"));
        workflow.setNegotiationPrice(new BigDecimal("12.50"));
        workflow.setPurchaseOrderStatus(PurchaseOrderStatus.NOT_RELEASED);
        return workflow;
    }

    private ElectricalProcurementWorkflow electricalManufacturingWorkflow(ElectricalPart part, Supplier supplier) {
        ElectricalProcurementWorkflow workflow = new ElectricalProcurementWorkflow();
        workflow.setElectricalPart(part);
        workflow.setWorkflowType(ElectricalModeOfPurchase.MANUFACTURE);
        workflow.setSupplier(supplier);
        workflow.setQuotationStatus(QuotationStatus.RECEIVED);
        workflow.setQuotationNumber("EL-MAN-QUOTE-101");
        workflow.setQuotationPrice(new BigDecimal("15.00"));
        workflow.setNegotiationPrice(new BigDecimal("12.50"));
        workflow.setPurchaseOrderStatus(PurchaseOrderStatus.NOT_RELEASED);
        return workflow;
    }

    private void assignSavedDocumentId(PurchaseOrderDocumentRepository documents) {
        when(documents.saveAndFlush(any(PurchaseOrderDocument.class))).thenAnswer(invocation -> {
            PurchaseOrderDocument document = invocation.getArgument(0);
            ReflectionTestUtils.setField(document, "id", 100L);
            return document;
        });
    }

    private PurchaseOrderDocument savedDocument(
            PurchaseOrderDocumentRepository documents, PurchaseOrderDocumentLineRepository lines) {
        ArgumentCaptor<PurchaseOrderDocument> captor = ArgumentCaptor.forClass(PurchaseOrderDocument.class);
        verify(documents).saveAndFlush(captor.capture());
        PurchaseOrderDocument document = captor.getValue();
        when(lines.findByPurchaseOrderIdOrderById(document.getId())).thenReturn(document.getLines());
        return document;
    }

    private Authentication authentication() {
        Authentication authentication = mock(Authentication.class);
        when(authentication.getName()).thenReturn("buyer@example.com");
        return authentication;
    }

    private PurchaseOrderCreateRequest request(Long componentId) {
        return new PurchaseOrderCreateRequest(
                List.of(componentId),
                LocalDate.of(2026, 12, 14),
                Map.of(1L, "QUOTE-" + componentId),
                Map.of(componentId, "85381010"),
                "Before Dispatch",
                "",
                "Ex-Works",
                null,
                "NOS",
                "GST Applicable");
    }

    private DesignParts partAndWorkflow(
            Long componentId,
            Supplier supplier,
            Projects project,
            DesignPartsRepository parts,
            PurchaseComponentWorkflowRepository workflows) {
        DesignParts part = new DesignParts();
        part.setPartNumber("PART-" + componentId);
        part.setPartName("Assembly part");
        part.setQuantity(new BigDecimal("2.000"));
        part.setModeOfPurchase(ModeOfPurchase.PURCHASE);
        part.setPartStatus(PartStatus.READY_TO_PURCHASE);
        when(parts.findByIdAndMainAssemblyProjectId(componentId, project.getId())).thenReturn(Optional.of(part));
        when(parts.findForUpdate(componentId, project.getId())).thenReturn(Optional.of(part));

        PurchaseComponentWorkflow workflow = new PurchaseComponentWorkflow();
        workflow.setDesignPart(part);
        workflow.setSupplier(supplier);
        workflow.setQuotationStatus(QuotationStatus.RECEIVED);
        workflow.setQuotationNumber("QUOTE-" + componentId);
        workflow.setQuotationPrice(new BigDecimal("15.00"));
        workflow.setNegotiationPrice(new BigDecimal("12.50"));
        workflow.setPurchaseOrderStatus(PurchaseOrderStatus.NOT_RELEASED);
        when(workflows.findByDesignPartId(componentId)).thenReturn(Optional.of(workflow));
        return part;
    }

    private Supplier supplier(Long id, String name) {
        Supplier supplier = new Supplier();
        ReflectionTestUtils.setField(supplier, "id", id);
        supplier.setName(name);
        supplier.setAddress("Bangalore");
        supplier.setPhone("08012345678");
        supplier.setEmail("supplier@example.com");
        supplier.setGstin("29AAAXXXXX1Z1");
        return supplier;
    }

    private PurchaseOrderCreateRequest request() {
        return new PurchaseOrderCreateRequest(
                List.of(101L, 102L),
                LocalDate.of(2026, 12, 14),
                Map.of(1L, "QUOTE-101", 2L, "QUOTE-102"),
                Map.of(101L, "85381010", 102L, "85381010"),
                "Before Dispatch",
                "",
                "Ex-Works",
                null,
                "NOS",
                "GST Applicable");
    }
}
