package com.nextfirst.plm;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.nextfirst.plm.assembly.repository.AssemblyComponentWorkflowRepository;
import com.nextfirst.plm.design.entity.DesignMainAssembly;
import com.nextfirst.plm.design.entity.DesignParts;
import com.nextfirst.plm.design.entity.ModeOfPurchase;
import com.nextfirst.plm.design.entity.PartStatus;
import com.nextfirst.plm.design.repository.DesignMainAssemblyRepository;
import com.nextfirst.plm.design.repository.DesignPartsRepository;
import com.nextfirst.plm.iolist.entity.ProjectIoList;
import com.nextfirst.plm.iolist.repository.ProjectIoListRepository;
import com.nextfirst.plm.project.entity.Projects;
import com.nextfirst.plm.project.repository.ProjectRepository;
import com.nextfirst.plm.sourcing.entity.AvailabilityStatus;
import com.nextfirst.plm.sourcing.entity.PartReceivedStatus;
import com.nextfirst.plm.sourcing.entity.PurchaseComponentWorkflow;
import com.nextfirst.plm.sourcing.entity.QualityStatus;
import com.nextfirst.plm.sourcing.repository.PurchaseComponentWorkflowRepository;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class PlmBackendApplicationTests {
    @Autowired
    private AssemblyComponentWorkflowRepository assemblyWorkflowRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private ProjectIoListRepository ioListRepository;

    @Autowired
    private DesignMainAssemblyRepository mainAssemblyRepository;

    @Autowired
    private DesignPartsRepository designPartsRepository;

    @Autowired
    private PurchaseComponentWorkflowRepository purchaseWorkflowRepository;

    @Test
    void contextLoads() {
    }

    @Test
    void assemblyEligibilityQueriesRunForProjectsWithoutComponents() {
        assertTrue(assemblyWorkflowRepository.findEligibleComponents(
                -1L,
                ModeOfPurchase.PURCHASE,
                ModeOfPurchase.MANUFACTURE,
                ModeOfPurchase.STOCK,
                PartReceivedStatus.RECEIVED,
                QualityStatus.OK,
                PartStatus.READY_TO_PURCHASE,
                AvailabilityStatus.AVAILABLE,
                PartStatus.AVAILABLE_IN_STOCK).isEmpty());
        assertTrue(assemblyWorkflowRepository.findEligiblePart(
                -1L,
                -1L,
                ModeOfPurchase.PURCHASE,
                ModeOfPurchase.MANUFACTURE,
                ModeOfPurchase.STOCK,
                PartReceivedStatus.RECEIVED,
                QualityStatus.OK,
                PartStatus.READY_TO_PURCHASE,
                AvailabilityStatus.AVAILABLE,
                PartStatus.AVAILABLE_IN_STOCK).isEmpty());
    }

    @Test
    void unavailableStockReturnedToPurchaseCanProceedWithFullRequiredQuantity() {
        Projects project = new Projects();
        project.setProjectNumber("STOCK-UNAVAILABLE-" + UUID.randomUUID().toString().substring(0, 8));
        project.setProjectName("Unavailable stock test");
        project.setCustomerName("Test customer");
        project = projectRepository.saveAndFlush(project);

        try {
            DesignMainAssembly assembly = new DesignMainAssembly();
            assembly.setProject(project);
            assembly.setAssemblyNumber("MAIN-1");
            assembly.setName("Main assembly");
            assembly.setCreatedBy("stock-unavailable-test");
            assembly = mainAssemblyRepository.saveAndFlush(assembly);

            DesignParts part = new DesignParts();
            part.setMainAssembly(assembly);
            part.setPartNumber("P-SPLIT");
            part.setPartName("Unavailable part");
            part.setQuantity(new BigDecimal("5"));
            part.setModeOfPurchase(ModeOfPurchase.PURCHASE);
            part.setPartStatus(PartStatus.READY_TO_PURCHASE);
            part.setCreatedBy("stock-unavailable-test");
            part = designPartsRepository.saveAndFlush(part);

            PurchaseComponentWorkflow workflow = new PurchaseComponentWorkflow();
            workflow.setDesignPart(part);
            workflow.setPartReceivedStatus(PartReceivedStatus.RECEIVED);
            workflow.setQualityStatus(QualityStatus.OK);
            purchaseWorkflowRepository.saveAndFlush(workflow);

            assertEquals(1, assemblyWorkflowRepository.findEligibleComponents(
                    project.getId(),
                    ModeOfPurchase.PURCHASE,
                    ModeOfPurchase.MANUFACTURE,
                    ModeOfPurchase.STOCK,
                    PartReceivedStatus.RECEIVED,
                    QualityStatus.OK,
                    PartStatus.READY_TO_PURCHASE,
                    AvailabilityStatus.AVAILABLE,
                    PartStatus.AVAILABLE_IN_STOCK).size());
        } finally {
            projectRepository.delete(project);
        }
    }

    @Test
    void projectIoListCellsRoundTripThroughJsonb() {
        Projects project = new Projects();
        project.setProjectNumber("IO-TEST-" + UUID.randomUUID().toString().substring(0, 8));
        project.setProjectName("IO List test");
        project.setCustomerName("Test customer");
        project = projectRepository.saveAndFlush(project);

        try {
            List<List<String>> cells = List.of(
                    List.of("Tag", "Signal", "Description"),
                    List.of("P-101", "DI", "Pressure\tlow"));
            ProjectIoList ioList = new ProjectIoList();
            ioList.setProject(project);
            ioList.setCells(cells);
            ioList.setUpdatedBy("io-list-test");
            ioListRepository.saveAndFlush(ioList);

            assertEquals(cells, ioListRepository.findByProjectId(project.getId()).orElseThrow().getCells());
        } finally {
            projectRepository.delete(project);
        }
    }

}
