package com.nextfirst.plm.design.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record DesignPartEditRequestReview(
        @NotNull Decision decision,
        @Size(max = 1000) String comment) {
    public enum Decision {
        APPROVE,
        REJECT
    }
}
