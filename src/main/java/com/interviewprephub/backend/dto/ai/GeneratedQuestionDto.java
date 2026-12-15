package com.interviewprephub.backend.dto.ai;

import com.interviewprephub.backend.entity.enums.Difficulty;
import com.interviewprephub.backend.entity.enums.ExperienceLevel;
import com.interviewprephub.backend.entity.enums.QuestionSource;
import com.interviewprephub.backend.entity.enums.QuestionType;

import java.time.LocalDateTime;
import java.util.List;

public record GeneratedQuestionDto(
        Long id,
        String technology,
        String topic,
        Difficulty difficulty,
        ExperienceLevel experienceLevel,
        QuestionType questionType,
        QuestionSource source,
        Long resumeId,
        String question,
        String answer,
        String explanation,
        String example,
        List<String> followUpQuestions,
        List<String> keyPoints,
        String basedOn,
        LocalDateTime createdAt) {
}
