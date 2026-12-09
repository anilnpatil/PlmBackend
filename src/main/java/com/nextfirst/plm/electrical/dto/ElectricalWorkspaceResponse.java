package com.nextfirst.plm.electrical.dto;

import java.util.List;

public record ElectricalWorkspaceResponse(
        List<ElectricalAssemblyResponse> assemblies,
        boolean canUpdate) {
}
