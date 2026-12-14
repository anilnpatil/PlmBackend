package com.nextfirst.plm.electrical.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nextfirst.plm.electrical.entity.ElectricalPart;
import com.nextfirst.plm.electrical.entity.ElectricalModeOfPurchase;
import com.nextfirst.plm.electrical.entity.ElectricalPartStatus;
import com.nextfirst.plm.sourcing.entity.AvailabilityStatus;
import com.nextfirst.plm.sourcing.entity.PartReceivedStatus;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderStatus;
import com.nextfirst.plm.sourcing.entity.QualityStatus;

public interface ElectricalPartRepository extends JpaRepository<ElectricalPart, Long> {
    List<ElectricalPart> findByAssemblyIdOrderByPartNumber(Long assemblyId);
    Optional<ElectricalPart> findByIdAndAssemblyProjectId(Long id, Long projectId);
    boolean existsByAssemblyIdAndPartNumberIgnoreCase(Long assemblyId, String partNumber);

    @Query("""
            select part from ElectricalPart part
            join fetch part.assembly assembly
            left join fetch assembly.parentAssembly parentAssembly
            where assembly.project.id = :projectId
              and part.modeOfPurchase = :mode
              and part.partStatus = :status
            order by assembly.id, part.partNumber
            """)
    List<ElectricalPart> findReadyForMode(
            @Param("projectId") Long projectId,
            @Param("mode") ElectricalModeOfPurchase mode,
            @Param("status") ElectricalPartStatus status);

    @Query("""
            select part from ElectricalPart part
            join fetch part.assembly assembly
            left join fetch assembly.parentAssembly parentAssembly
            where assembly.project.id = :projectId
              and part.modeOfPurchase = :mode
              and part.partStatus = :status
              and exists (
                select workflow.id from ElectricalProcurementWorkflow workflow
                where workflow.electricalPart = part
                  and workflow.workflowType = :mode
                  and workflow.purchaseOrderStatus = :releasedStatus
              )
            order by assembly.id, part.partNumber
            """)
    List<ElectricalPart> findReadyForReceiving(
            @Param("projectId") Long projectId,
            @Param("mode") ElectricalModeOfPurchase mode,
            @Param("status") ElectricalPartStatus status,
            @Param("releasedStatus") PurchaseOrderStatus releasedStatus);

    @Query("""
            select part from ElectricalPart part
            join fetch part.assembly assembly
            left join fetch assembly.parentAssembly parentAssembly
            where assembly.project.id = :projectId
              and part.modeOfPurchase = :mode
              and part.partStatus = :status
              and exists (
                select workflow.id from ElectricalProcurementWorkflow workflow
                where workflow.electricalPart = part
                  and workflow.workflowType = :mode
                  and workflow.purchaseOrderStatus = :releasedStatus
                  and workflow.partReceivedStatus = :receivedStatus
              )
            order by assembly.id, part.partNumber
            """)
    List<ElectricalPart> findReadyForQuality(
            @Param("projectId") Long projectId,
            @Param("mode") ElectricalModeOfPurchase mode,
            @Param("status") ElectricalPartStatus status,
            @Param("releasedStatus") PurchaseOrderStatus releasedStatus,
            @Param("receivedStatus") PartReceivedStatus receivedStatus);

    @Query("""
            select part from ElectricalPart part
            join fetch part.assembly assembly
            left join fetch assembly.parentAssembly parentAssembly
            where assembly.project.id = :projectId
              and part.partStatus = :status
              and (
                (part.modeOfPurchase = :purchaseMode and exists (
                    select workflow.id from ElectricalProcurementWorkflow workflow
                    where workflow.electricalPart = part
                      and workflow.workflowType = :purchaseMode
                      and workflow.partReceivedStatus = :receivedStatus
                      and workflow.qualityStatus = :qualityStatus
                ))
                or
                (part.modeOfPurchase = :manufacturingMode and exists (
                    select workflow.id from ElectricalProcurementWorkflow workflow
                    where workflow.electricalPart = part
                      and workflow.workflowType = :manufacturingMode
                      and workflow.partReceivedStatus = :receivedStatus
                      and workflow.qualityStatus = :qualityStatus
                ))
                or
                (part.modeOfPurchase = :stockMode and (
                    not exists (
                        select stockItem.id from ElectricalStockItem stockItem
                        where stockItem.electricalPart = part
                    )
                    or exists (
                        select availableStockItem.id from ElectricalStockItem availableStockItem
                        where availableStockItem.electricalPart = part
                          and availableStockItem.availabilityStatus = :availabilityStatus
                    )
                ))
              )
            order by assembly.id, part.partNumber
            """)
    List<ElectricalPart> findReadyForAssembly(
            @Param("projectId") Long projectId,
            @Param("status") ElectricalPartStatus status,
            @Param("purchaseMode") ElectricalModeOfPurchase purchaseMode,
            @Param("receivedStatus") PartReceivedStatus receivedStatus,
            @Param("qualityStatus") QualityStatus qualityStatus,
            @Param("manufacturingMode") ElectricalModeOfPurchase manufacturingMode,
            @Param("stockMode") ElectricalModeOfPurchase stockMode,
            @Param("availabilityStatus") AvailabilityStatus availabilityStatus);

    @Query("""
            select part from ElectricalPart part
            join fetch part.assembly assembly
            left join fetch assembly.parentAssembly parentAssembly
            where assembly.project.id = :projectId
              and part.id = :partId
              and part.partStatus = :status
              and (
                (part.modeOfPurchase = :purchaseMode and exists (
                    select workflow.id from ElectricalProcurementWorkflow workflow
                    where workflow.electricalPart = part
                      and workflow.workflowType = :purchaseMode
                      and workflow.partReceivedStatus = :receivedStatus
                      and workflow.qualityStatus = :qualityStatus
                ))
                or
                (part.modeOfPurchase = :manufacturingMode and exists (
                    select workflow.id from ElectricalProcurementWorkflow workflow
                    where workflow.electricalPart = part
                      and workflow.workflowType = :manufacturingMode
                      and workflow.partReceivedStatus = :receivedStatus
                      and workflow.qualityStatus = :qualityStatus
                ))
                or
                (part.modeOfPurchase = :stockMode and (
                    not exists (
                        select stockItem.id from ElectricalStockItem stockItem
                        where stockItem.electricalPart = part
                    )
                    or exists (
                        select availableStockItem.id from ElectricalStockItem availableStockItem
                        where availableStockItem.electricalPart = part
                          and availableStockItem.availabilityStatus = :availabilityStatus
                    )
                ))
              )
            """)
    Optional<ElectricalPart> findReadyForAssembly(
            @Param("projectId") Long projectId,
            @Param("partId") Long partId,
            @Param("status") ElectricalPartStatus status,
            @Param("purchaseMode") ElectricalModeOfPurchase purchaseMode,
            @Param("receivedStatus") PartReceivedStatus receivedStatus,
            @Param("qualityStatus") QualityStatus qualityStatus,
            @Param("manufacturingMode") ElectricalModeOfPurchase manufacturingMode,
            @Param("stockMode") ElectricalModeOfPurchase stockMode,
            @Param("availabilityStatus") AvailabilityStatus availabilityStatus);
}
