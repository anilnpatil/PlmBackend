package com.nextfirst.plm.sourcing.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nextfirst.plm.sourcing.entity.PurchaseOrderDocumentLine;

public interface PurchaseOrderDocumentLineRepository extends JpaRepository<PurchaseOrderDocumentLine, Long> {
    List<PurchaseOrderDocumentLine> findByPurchaseOrderIdOrderById(Long purchaseOrderId);
    boolean existsByComponentTypeAndComponentId(String componentType, Long componentId);
}
