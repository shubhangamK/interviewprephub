package com.interviewprephub.backend.dto.ai;

import com.interviewprephub.backend.entity.enums.Difficulty;
import com.interviewprephub.backend.entity.enums.QuestionType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Either {@code questionId} (a question the user generated) or {@code question} text must be
 * supplied. Metadata is taken from the stored question when an id is given.
 */
public record EvaluateAnswerRequest(
        Long questionId,
        @Size(max = 4000) String question,
        @NotBlank @Size(min = 2, max = 12000) String answer,
        @Size(max = 60) @Pattern(regexp = "^$|" + ValidationPatterns.LABEL, message = ValidationPatterns.LABEL_MESSAGE)
        String technology,
        @Size(max = 120) @Pattern(regexp = "^$|" + ValidationPatterns.LABEL, message = ValidationPatterns.LABEL_MESSAGE)
        String topic,
        Difficulty difficulty,
        QuestionType questionType,
        @Size(max = 30) @Pattern(regexp = "^$|^[A-Za-z0-9+#. -]{1,30}$") String language) {
}
