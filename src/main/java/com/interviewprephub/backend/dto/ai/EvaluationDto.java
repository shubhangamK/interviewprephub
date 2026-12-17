package com.interviewprephub.backend.dto.ai;

import com.interviewprephub.backend.dto.ai.payload.CodingAnalysis;
import com.interviewprephub.backend.entity.enums.Difficulty;
import com.interviewprephub.backend.entity.enums.QuestionType;

import java.time.LocalDateTime;
import java.util.List;

public record EvaluationDto(
        Long id,
        Long questionId,
        Long mockSessionId,
        String question,
        String answer,
        String technology,
        String topic,
        Difficulty difficulty,
        QuestionType questionType,
        int overallScore,
        ScoreBreakdown scores,
        List<String> strengths,
        List<String> weaknesses,
        List<String> missingConcepts,
        List<String> suggestedImprovements,
        String idealAnswer,
        String summary,
        CodingAnalysis codingAnalysis,
        LocalDateTime createdAt) {

    public record ScoreBreakdown(Integer correctness, Integer completeness, Integer technicalDepth,
                                 Integer clarity, Integer relevance) {
    }
}
