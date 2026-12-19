package com.nextfirst.plm;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.nextfirst.plm.assembly.repository.AssemblyComponentWorkflowRepository;
import com.nextfirst.plm.design.entity.ModeOfPurchase;
import com.nextfirst.plm.design.entity.PartStatus;
import com.nextfirst.plm.iolist.entity.ProjectIoList;
import com.nextfirst.plm.iolist.repository.ProjectIoListRepository;
import com.nextfirst.plm.project.entity.Projects;
import com.nextfirst.plm.project.repository.ProjectRepository;
import com.nextfirst.plm.sourcing.entity.AvailabilityStatus;
import com.nextfirst.plm.sourcing.entity.PartReceivedStatus;
import com.nextfirst.plm.sourcing.entity.QualityStatus;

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
                AvailabilityStatus.AVAILABLE).isEmpty());
        assertTrue(assemblyWorkflowRepository.findEligiblePart(
                -1L,
                -1L,
                ModeOfPurchase.PURCHASE,
                ModeOfPurchase.MANUFACTURE,
                ModeOfPurchase.STOCK,
                PartReceivedStatus.RECEIVED,
                QualityStatus.OK,
                PartStatus.READY_TO_PURCHASE,
                AvailabilityStatus.AVAILABLE).isEmpty());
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
