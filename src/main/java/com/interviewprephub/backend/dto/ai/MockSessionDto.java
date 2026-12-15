package com.interviewprephub.backend.dto.ai;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.interviewprephub.backend.dto.ai.payload.MockReportPayload;
import com.interviewprephub.backend.entity.enums.Difficulty;
import com.interviewprephub.backend.entity.enums.ExperienceLevel;
import com.interviewprephub.backend.entity.enums.InterviewStatus;

import java.time.LocalDateTime;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record MockSessionDto(
        Long id,
        String role,
        String technology,
        ExperienceLevel experienceLevel,
        Difficulty initialDifficulty,
        Difficulty currentDifficulty,
        InterviewStatus status,
        int totalQuestions,
        int questionsAnswered,
        Double averageScore,
        MockTurnDto currentQuestion,
        List<MockTurnDto> turns,
        MockReportPayload report,
        LocalDateTime startedAt,
        LocalDateTime completedAt) {
}
