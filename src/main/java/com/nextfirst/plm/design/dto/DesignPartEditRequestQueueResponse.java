package com.nextfirst.plm.design.dto;

import java.util.List;

public record DesignPartEditRequestQueueResponse(
        boolean canReview,
        List<DesignPartEditRequestResponse> requests) {
}
