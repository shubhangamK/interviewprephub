package com.interviewprephub.backend.dto.ai.payload;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Final mock interview report. {@code overallScore} is always computed server-side from the
 * per-question scores; {@code generatedBy} is {@code AI} or {@code AGGREGATE} (when the provider
 * was unavailable and the report was built from stored evaluations).
 */
public record MockReportPayload(
        Double overallScore,
        @NotBlank @Size(max = 3000) String summary,
        @NotNull @Size(max = 10) List<String> strengths,
        @NotNull @Size(max = 10) List<String> weaknesses,
        @NotNull @Size(max = 10) List<String> improvementAreas,
        @Size(max = 20) List<@Valid TopicScore> topicBreakdown,
        @Size(max = 40) String recommendation,
        String generatedBy) {

    public record TopicScore(@NotBlank String topic, Double score, @Size(max = 500) String comment) {
    }

    public MockReportPayload withServerFields(Double score, String source) {
        return new MockReportPayload(score, summary, strengths, weaknesses, improvementAreas, topicBreakdown,
                recommendation, source);
    }
}
