package com.interviewprephub.backend.dto.ai;

import com.interviewprephub.backend.entity.enums.Difficulty;
import com.interviewprephub.backend.entity.enums.QuestionType;

import java.time.LocalDateTime;

public record MockTurnDto(
        Long id,
        int turnNumber,
        String question,
        QuestionType questionType,
        String topic,
        Difficulty difficulty,
        String answer,
        Integer score,
        Long evaluationId,
        LocalDateTime askedAt,
        LocalDateTime answeredAt) {
}
