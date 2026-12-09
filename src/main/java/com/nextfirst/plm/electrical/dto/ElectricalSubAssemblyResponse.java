package com.nextfirst.plm.electrical.dto;

import java.time.Instant;
import java.util.List;

public record ElectricalSubAssemblyResponse(
        Long id,
        Long parentAssemblyId,
        String assemblyNumber,
        String name,
        String description,
        String createdBy,
        Instant createdAt,
        List<ElectricalPartResponse> parts) {
}
