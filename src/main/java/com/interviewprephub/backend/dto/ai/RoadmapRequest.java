package com.interviewprephub.backend.dto.ai;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RoadmapRequest(
        @Size(max = 80) @Pattern(regexp = "^$|" + ValidationPatterns.LABEL, message = ValidationPatterns.LABEL_MESSAGE)
        String targetRole,
        @Min(1) @Max(12) Integer weeks,
        @Min(1) @Max(60) Integer hoursPerWeek) {
}
