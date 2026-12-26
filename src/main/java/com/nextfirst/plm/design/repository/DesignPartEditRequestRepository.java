package com.nextfirst.plm.design.repository;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nextfirst.plm.design.entity.DesignPartEditRequest;
import com.nextfirst.plm.design.entity.DesignPartEditRequestStatus;
import com.nextfirst.plm.design.entity.ModeOfPurchase;

public interface DesignPartEditRequestRepository extends JpaRepository<DesignPartEditRequest, Long> {
    List<DesignPartEditRequest> findByDesignPartMainAssemblyProjectIdOrderByRequestedAtDesc(Long projectId);

    List<DesignPartEditRequest> findByDesignPartMainAssemblyProjectIdAndRequestedByOrderByRequestedAtDesc(
            Long projectId, String requestedBy);

    List<DesignPartEditRequest> findByDesignPartMainAssemblyProjectIdAndModeOfPurchaseAndStatusOrderByRequestedAtAsc(
            Long projectId, ModeOfPurchase modeOfPurchase, DesignPartEditRequestStatus status);

    boolean existsByDesignPartIdAndStatusIn(Long designPartId, Set<DesignPartEditRequestStatus> statuses);

    Optional<DesignPartEditRequest> findFirstByDesignPartIdAndStatusOrderByRequestedAtDesc(
            Long designPartId, DesignPartEditRequestStatus status);

    Optional<DesignPartEditRequest> findByIdAndDesignPartMainAssemblyProjectId(Long id, Long projectId);
}
