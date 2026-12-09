package com.nextfirst.plm.electrical.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nextfirst.plm.electrical.entity.ElectricalStockItem;

public interface ElectricalStockItemRepository extends JpaRepository<ElectricalStockItem, Long> {
    Optional<ElectricalStockItem> findByElectricalPartId(Long electricalPartId);
    List<ElectricalStockItem> findByElectricalPartIdIn(Collection<Long> electricalPartIds);
}
