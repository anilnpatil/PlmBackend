package com.nextfirst.plm.electrical.repository;

import java.util.Optional;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nextfirst.plm.electrical.entity.ElectricalAssemblyWorkflow;

public interface ElectricalAssemblyWorkflowRepository extends JpaRepository<ElectricalAssemblyWorkflow, Long> {
    Optional<ElectricalAssemblyWorkflow> findByElectricalPartId(Long electricalPartId);
    List<ElectricalAssemblyWorkflow> findByElectricalPartIdIn(Collection<Long> electricalPartIds);
}
