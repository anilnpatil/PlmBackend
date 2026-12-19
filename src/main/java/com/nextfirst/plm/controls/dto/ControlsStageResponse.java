package com.nextfirst.plm.controls.dto;

import java.time.LocalDate;

import com.nextfirst.plm.controls.entity.ControlsStage;
import com.nextfirst.plm.controls.entity.ControlsStageStatus;

public record ControlsStageResponse(
        ControlsStage stage,
        ControlsStageStatus status,
        LocalDate startDate,
        LocalDate completeDate) {
}
