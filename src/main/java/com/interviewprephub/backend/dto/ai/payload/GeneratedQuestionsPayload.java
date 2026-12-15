package com.interviewprephub.backend.dto.ai.payload;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Structured output schema for question generation (generic and resume-based). */
public record GeneratedQuestionsPayload(@NotEmpty @Size(max = 15) List<@Valid Item> questions) {

    public record Item(
            @NotBlank @Size(max = 4000) String question,
            String type,
            String difficulty,
            @Size(max = 150) String topic,
            @NotBlank @Size(max = 20000) String answer,
            @Size(max = 10000) String explanation,
            @Size(max = 10000) String example,
            @Size(max = 10) List<@NotBlank String> followUpQuestions,
            @Size(max = 12) List<@NotBlank String> keyPoints,
            @Size(max = 300) String basedOn) {
    }
}
