package com.mnjlabs.zoheret.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public final class RatingDtos {
    private RatingDtos() {
    }

    public record RatingRequest(@Min(1) @Max(5) int stars) {
    }

    /** average has one decimal; it is 0 while count is 0. */
    public record RatingSummary(double average, long count) {
        public static final RatingSummary NONE = new RatingSummary(0, 0);
    }
}
