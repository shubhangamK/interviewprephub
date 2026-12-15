package com.interviewprephub.backend.dto.ai;

import com.interviewprephub.backend.entity.enums.Difficulty;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ResumeQuestionsRequest(
        @Min(1) @Max(10) Integer count,
        @NotNull Difficulty difficulty,
        Focus focus,
        @Size(max = 80) @Pattern(regexp = "^$|" + ValidationPatterns.LABEL, message = ValidationPatterns.LABEL_MESSAGE)
        String targetRole) {

    public enum Focus { PROJECTS, SKILLS, EXPERIENCE, MIXED }

    public int countOrDefault() {
        return count == null ? 5 : count;
    }

    public Focus focusOrDefault() {
        return focus == null ? Focus.MIXED : focus;
    }
}
