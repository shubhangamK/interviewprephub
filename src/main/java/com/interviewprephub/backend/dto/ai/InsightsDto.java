package com.interviewprephub.backend.dto.ai;

import java.time.LocalDate;
import java.util.List;

/** Deterministic performance analysis (no AI call) used by the UI and as roadmap input. */
public record InsightsDto(
        int totalEvaluations,
        Double averageScore,
        int completedMockInterviews,
        Double averageMockScore,
        List<TopicPerformance> topics,
        List<TopicPerformance> weakTopics,
        List<TopicPerformance> strongTopics,
        List<ConceptGap> frequentMissingConcepts,
        List<GeneratedQuestionDto> recommendedQuestions,
        List<String> recommendedTopics) {

    public record TopicPerformance(String technology, String topic, int attempts, double averageScore,
                                   Integer latestScore, String trend, LocalDate lastPracticed) {
    }

    public record ConceptGap(String concept, int occurrences) {
    }
}
