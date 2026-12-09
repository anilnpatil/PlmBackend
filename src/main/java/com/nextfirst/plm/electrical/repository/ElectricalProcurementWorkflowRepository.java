package com.nextfirst.plm.electrical.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.nextfirst.plm.electrical.entity.ElectricalModeOfPurchase;
import com.nextfirst.plm.electrical.entity.ElectricalProcurementWorkflow;

public interface ElectricalProcurementWorkflowRepository
        extends JpaRepository<ElectricalProcurementWorkflow, Long> {
    Optional<ElectricalProcurementWorkflow> findByElectricalPartIdAndWorkflowType(
            Long electricalPartId, ElectricalModeOfPurchase workflowType);

    @EntityGraph(attributePaths = "supplier")
    List<ElectricalProcurementWorkflow> findByElectricalPartIdInAndWorkflowType(
            Collection<Long> electricalPartIds, ElectricalModeOfPurchase workflowType);
}
