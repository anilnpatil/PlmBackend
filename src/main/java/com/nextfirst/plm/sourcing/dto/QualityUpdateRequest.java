package com.nextfirst.plm.sourcing.dto;

import com.nextfirst.plm.sourcing.entity.QualityStatus;

import jakarta.validation.constraints.NotNull;

public record QualityUpdateRequest(@NotNull QualityStatus qualityStatus) {
}
