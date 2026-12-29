package com.nextfirst.plm.sourcing.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.nextfirst.plm.sourcing.entity.PurchaseOrderDiscipline;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderDocument;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderFlow;

public interface PurchaseOrderDocumentRepository extends JpaRepository<PurchaseOrderDocument, Long> {
    @EntityGraph(attributePaths = { "project", "supplier", "lines" })
    List<PurchaseOrderDocument> findByProjectIdAndDisciplineAndWorkflowTypeOrderByCreatedAtDesc(
            Long projectId, PurchaseOrderDiscipline discipline, PurchaseOrderFlow workflowType);

    @EntityGraph(attributePaths = { "project", "supplier", "lines" })
    Optional<PurchaseOrderDocument> findByIdAndProjectId(Long id, Long projectId);

    @EntityGraph(attributePaths = { "project" })
    List<PurchaseOrderDocument> findAllByOrderByIdAsc();

    @Query(value = "SELECT nextval('purchase_order_number_seq')", nativeQuery = true)
    Long nextOrderNumberSequence();
}
