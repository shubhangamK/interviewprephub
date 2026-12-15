package com.interviewprephub.backend.dto.ai;

import com.interviewprephub.backend.entity.enums.Difficulty;
import com.interviewprephub.backend.entity.enums.ExperienceLevel;
import jakarta.validation.constraints.*;

public record StartMockInterviewRequest(
        @NotBlank @Size(max = 80) @Pattern(regexp = ValidationPatterns.LABEL, message = ValidationPatterns.LABEL_MESSAGE)
        String role,
        @NotBlank @Size(max = 60) @Pattern(regexp = ValidationPatterns.LABEL, message = ValidationPatterns.LABEL_MESSAGE)
        String technology,
        @NotNull Difficulty difficulty,
        ExperienceLevel experienceLevel,
        @Min(3) @Max(12) Integer totalQuestions) {

    public int totalOrDefault() {
        return totalQuestions == null ? 5 : totalQuestions;
    }
}
