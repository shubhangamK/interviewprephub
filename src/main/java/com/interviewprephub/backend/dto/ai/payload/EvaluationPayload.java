package com.interviewprephub.backend.dto.ai.payload;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Structured output schema for answer evaluation. Scores are range-validated before use. */
public record EvaluationPayload(
        @NotNull @Min(0) @Max(100) Integer overallScore,
        @NotNull @Valid Scores scores,
        @NotNull @Size(max = 10) List<String> strengths,
        @NotNull @Size(max = 10) List<String> weaknesses,
        @NotNull @Size(max = 15) List<String> missingConcepts,
        @NotNull @Size(max = 10) List<String> suggestedImprovements,
        @NotBlank @Size(max = 20000) String idealAnswer,
        @Size(max = 2000) String summary,
        @Valid CodingAnalysis codingAnalysis) {

    public record Scores(
            @NotNull @Min(0) @Max(10) Integer correctness,
            @NotNull @Min(0) @Max(10) Integer completeness,
            @NotNull @Min(0) @Max(10) Integer technicalDepth,
            @NotNull @Min(0) @Max(10) Integer clarity,
            @NotNull @Min(0) @Max(10) Integer relevance) {
    }
}
