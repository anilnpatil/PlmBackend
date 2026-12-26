package com.nextfirst.plm.design.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DesignPartEditRequestCreate(
        @NotBlank @Size(max = 1000) String reason) {
}
