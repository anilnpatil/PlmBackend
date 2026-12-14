package com.nextfirst.plm.electrical.dto;

import com.nextfirst.plm.sourcing.entity.QualityStatus;

import jakarta.validation.constraints.NotNull;

public record ElectricalQualityUpdateRequest(@NotNull QualityStatus qualityStatus) {
}
