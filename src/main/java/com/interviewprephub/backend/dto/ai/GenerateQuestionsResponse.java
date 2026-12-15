package com.interviewprephub.backend.dto.ai;

import java.util.List;

public record GenerateQuestionsResponse(
        List<GeneratedQuestionDto> questions,
        int requested,
        int duplicatesSkipped,
        String provider,
        String model) {
}
