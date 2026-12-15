package com.interviewprephub.backend.dto.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SubmitMockAnswerRequest(
        @NotNull Long turnId,
        @NotBlank @Size(min = 2, max = 12000) String answer) {
}
