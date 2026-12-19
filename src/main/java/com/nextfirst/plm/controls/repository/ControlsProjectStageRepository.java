package com.nextfirst.plm.controls.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nextfirst.plm.controls.entity.ControlsProjectStage;
import com.nextfirst.plm.controls.entity.ControlsStage;

public interface ControlsProjectStageRepository
        extends JpaRepository<ControlsProjectStage, Long> {
    List<ControlsProjectStage> findByProjectIdOrderById(Long projectId);
    Optional<ControlsProjectStage> findByProjectIdAndStage(Long projectId, ControlsStage stage);
}
