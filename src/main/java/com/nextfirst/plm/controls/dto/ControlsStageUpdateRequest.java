package com.nextfirst.plm.controls.dto;

import com.nextfirst.plm.controls.entity.ControlsStageStatus;

import jakarta.validation.constraints.NotNull;

public record ControlsStageUpdateRequest(@NotNull ControlsStageStatus status) {
}
