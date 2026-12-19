package com.nextfirst.plm.electrical.service;

import org.springframework.stereotype.Component;

import com.nextfirst.plm.electrical.entity.ElectricalModeOfPurchase;
import com.nextfirst.plm.electrical.entity.ElectricalPart;
import com.nextfirst.plm.electrical.entity.ElectricalPartStatus;
import com.nextfirst.plm.electrical.exception.ElectricalResourceNotFoundException;
import com.nextfirst.plm.electrical.repository.ElectricalPartRepository;
import com.nextfirst.plm.project.exception.ProjectNotFoundException;
import com.nextfirst.plm.project.repository.ProjectRepository;

@Component
public class ElectricalProcurementPartValidator {
    private final ElectricalPartRepository partRepository;
    private final ProjectRepository projectRepository;

    public ElectricalProcurementPartValidator(
            ElectricalPartRepository partRepository,
            ProjectRepository projectRepository) {
        this.partRepository = partRepository;
        this.projectRepository = projectRepository;
    }

    public ElectricalPart requireReadyProcurementPart(Long projectId, Long electricalPartId) {
        projectRepository.findById(projectId).orElseThrow(() -> new ProjectNotFoundException(projectId));
        ElectricalPart part = partRepository.findByIdAndAssemblyProjectId(electricalPartId, projectId)
                .orElseThrow(() -> new ElectricalResourceNotFoundException("Electrical part", electricalPartId));
        if ((part.getModeOfPurchase() != ElectricalModeOfPurchase.PURCHASE
                && part.getModeOfPurchase() != ElectricalModeOfPurchase.MANUFACTURE)
                || part.getPartStatus() != ElectricalPartStatus.READY_TO_PURCHASE) {
            throw new IllegalArgumentException(
                    "Only electrical purchase and manufacturing parts ready for workflow can be updated.");
        }
        return part;
    }
}
