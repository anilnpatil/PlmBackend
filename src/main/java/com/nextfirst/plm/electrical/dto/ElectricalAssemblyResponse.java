package com.nextfirst.plm.electrical.dto;

import java.time.Instant;
import java.util.List;

public record ElectricalAssemblyResponse(
        Long id,
        Long projectId,
        String assemblyNumber,
        String name,
        String description,
        String createdBy,
        Instant createdAt,
        List<ElectricalPartResponse> parts,
        List<ElectricalSubAssemblyResponse> subAssemblies) {
}
