package com.nextfirst.plm.electrical.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nextfirst.plm.electrical.entity.ElectricalAssembly;

public interface ElectricalAssemblyRepository extends JpaRepository<ElectricalAssembly, Long> {
    List<ElectricalAssembly> findByProjectIdAndParentAssemblyIsNullOrderById(Long projectId);
    List<ElectricalAssembly> findByParentAssemblyIdOrderById(Long parentAssemblyId);
    Optional<ElectricalAssembly> findByIdAndProjectId(Long id, Long projectId);
    boolean existsByProjectIdAndParentAssemblyIsNullAndAssemblyNumberIgnoreCase(
            Long projectId, String assemblyNumber);
    boolean existsByParentAssemblyIdAndAssemblyNumberIgnoreCase(Long parentAssemblyId, String assemblyNumber);
}
