package com.interviewprephub.backend.dto.ai;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Result of answering a mock interview question: the evaluation, the adapted next question
 * (if the interview continues) and the session state (including the report when complete).
 * {@code nextQuestionError} is set if the answer was saved but the next question could not be
 * generated; the client can retry via {@code POST /next-question}.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record MockAnswerResponse(
        EvaluationDto evaluation,
        String difficultyChange,
        MockSessionDto session,
        String nextQuestionError) {
}
