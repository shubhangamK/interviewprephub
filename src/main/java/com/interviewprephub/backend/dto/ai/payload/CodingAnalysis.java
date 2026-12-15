package com.interviewprephub.backend.dto.ai.payload;

import jakarta.validation.constraints.Size;

import java.util.List;

public record CodingAnalysis(
        Boolean isCorrect,
        @Size(max = 15) List<String> edgeCasesHandled,
        @Size(max = 15) List<String> edgeCasesMissed,
        @Size(max = 120) String timeComplexity,
        @Size(max = 120) String spaceComplexity,
        @Size(max = 120) String optimalTimeComplexity,
        @Size(max = 15) List<String> codeQualityNotes) {
}
