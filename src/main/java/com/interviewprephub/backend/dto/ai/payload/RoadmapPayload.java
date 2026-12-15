package com.interviewprephub.backend.dto.ai.payload;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record RoadmapPayload(
        @NotBlank @Size(max = 3000) String summary,
        @NotNull @Size(max = 10) List<@Valid FocusArea> focusAreas,
        @NotEmpty @Size(max = 12) List<@Valid Week> weeks,
        @Size(max = 10) List<String> dailyHabits) {

    public record FocusArea(@NotBlank String topic, @Size(max = 600) String reason, String priority) {
    }

    public record Week(Integer week, @NotBlank @Size(max = 200) String theme,
                       @Size(max = 10) List<String> goals,
                       @Size(max = 15) List<String> topics,
                       @Size(max = 12) List<String> practiceTasks,
                       @Size(max = 500) String milestone) {
    }
}
