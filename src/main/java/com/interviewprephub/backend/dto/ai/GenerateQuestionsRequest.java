package com.interviewprephub.backend.dto.ai;

import com.interviewprephub.backend.entity.enums.Difficulty;
import com.interviewprephub.backend.entity.enums.ExperienceLevel;
import com.interviewprephub.backend.entity.enums.QuestionType;
import jakarta.validation.constraints.*;

import java.util.List;

public record GenerateQuestionsRequest(
        @NotBlank @Size(max = 60) @Pattern(regexp = ValidationPatterns.LABEL, message = ValidationPatterns.LABEL_MESSAGE)
        String technology,
        @Size(max = 120) @Pattern(regexp = "^$|" + ValidationPatterns.LABEL, message = ValidationPatterns.LABEL_MESSAGE)
        String topic,
        @NotNull Difficulty difficulty,
        @NotNull ExperienceLevel experienceLevel,
        @Size(max = 5) List<@NotNull QuestionType> questionTypes,
        @Min(1) @Max(10) Integer count) {

    public int countOrDefault() {
        return count == null ? 5 : count;
    }

    public List<QuestionType> typesOrDefault() {
        return questionTypes == null || questionTypes.isEmpty() ? List.of(QuestionType.THEORETICAL) : questionTypes;
    }
}
