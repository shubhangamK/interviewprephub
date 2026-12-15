package com.interviewprephub.backend.dto.ai.payload;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record MockQuestionPayload(
        @NotBlank @Size(max = 4000) String question,
        String type,
        @Size(max = 150) String topic) {
}
