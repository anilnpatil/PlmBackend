package com.nextfirst.plm.sourcing.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.nextfirst.plm.auth.service.AuthAuditService;
import com.nextfirst.plm.design.entity.DesignMainAssembly;
import com.nextfirst.plm.design.entity.DesignParts;
import com.nextfirst.plm.design.entity.ModeOfPurchase;
import com.nextfirst.plm.design.entity.PartStatus;
import com.nextfirst.plm.design.repository.DesignPartsRepository;
import com.nextfirst.plm.project.repository.ProjectRepository;
import com.nextfirst.plm.sourcing.dto.PartReceiptUpdateRequest;
import com.nextfirst.plm.sourcing.entity.PartReceivedStatus;
import com.nextfirst.plm.sourcing.entity.PurchaseComponentWorkflow;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderStatus;
import com.nextfirst.plm.sourcing.repository.ManufacturingComponentWorkflowRepository;
import com.nextfirst.plm.sourcing.repository.PurchaseComponentWorkflowRepository;

class ProjectProcurementWorkflowServiceTest {
    private final DesignPartsRepository designPartsRepository = mock(DesignPartsRepository.class);
    private final PurchaseComponentWorkflowRepository purchaseWorkflowRepository =
            mock(PurchaseComponentWorkflowRepository.class);
    private final ManufacturingComponentWorkflowRepository manufacturingWorkflowRepository =
            mock(ManufacturingComponentWorkflowRepository.class);
    private final ProjectRepository projectRepository = mock(ProjectRepository.class);
    private final AuthAuditService auditService = mock(AuthAuditService.class);
    private final ProjectProcurementWorkflowService service = new ProjectProcurementWorkflowService(
            designPartsRepository,
            purchaseWorkflowRepository,
            manufacturingWorkflowRepository,
            projectRepository,
            auditService);

    @Test
    void receiptStatusChangesSetOrClearTheServerManagedDate() {
        when(projectRepository.findById(7L)).thenReturn(Optional.of(new com.nextfirst.plm.project.entity.Projects()));
        DesignMainAssembly assembly = new DesignMainAssembly();
        assembly.setAssemblyNumber("MAIN-1");
        assembly.setName("Main assembly");
        DesignParts part = new DesignParts();
        ReflectionTestUtils.setField(part, "id", 31L);
        part.setMainAssembly(assembly);
        part.setPartNumber("P-31");
        part.setPartName("Bracket");
        part.setModeOfPurchase(ModeOfPurchase.PURCHASE);
        part.setPartStatus(PartStatus.READY_TO_PURCHASE);
        when(designPartsRepository.findByIdAndMainAssemblyProjectId(31L, 7L))
                .thenReturn(Optional.of(part));

        PurchaseComponentWorkflow workflow = new PurchaseComponentWorkflow();
        workflow.setDesignPart(part);
        workflow.setPurchaseOrderStatus(PurchaseOrderStatus.RELEASED);
        when(purchaseWorkflowRepository.findByDesignPartId(31L)).thenReturn(Optional.of(workflow));
        when(purchaseWorkflowRepository.save(any(PurchaseComponentWorkflow.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var received = service.updateReceipt(
                7L, 31L, new PartReceiptUpdateRequest(PartReceivedStatus.RECEIVED), null);
        assertEquals(LocalDate.now(), received.partReceivingDate());

        var reopened = service.updateReceipt(
                7L, 31L, new PartReceiptUpdateRequest(PartReceivedStatus.NOT_RECEIVED), null);
        assertNull(reopened.partReceivingDate());
    }
}
