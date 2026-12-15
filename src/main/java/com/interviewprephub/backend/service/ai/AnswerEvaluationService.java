package com.interviewprephub.backend.service.ai;

import com.interviewprephub.backend.dto.ai.EvaluateAnswerRequest;
import com.interviewprephub.backend.dto.ai.EvaluationDto;
import com.interviewprephub.backend.dto.ai.PageResponse;
import com.interviewprephub.backend.entity.AnswerEvaluation;
import com.interviewprephub.backend.entity.User;
import com.interviewprephub.backend.entity.enums.Difficulty;
import com.interviewprephub.backend.entity.enums.QuestionType;

import java.util.List;

public interface AnswerEvaluationService {

    EvaluationDto evaluate(EvaluateAnswerRequest request, User user);

    /** Evaluates and persists an answer given in a mock interview. */
    AnswerEvaluation evaluateForMockInterview(EvaluationContext context, User user, Long mockSessionId);

    PageResponse<EvaluationDto> list(User user, int page, int size);

    EvaluationDto get(Long id, User user);

    /** Everything the evaluator needs to know about the question being answered. */
    record EvaluationContext(Long questionId, String question, String answer, String technology, String topic,
                             Difficulty difficulty, QuestionType questionType, String language,
                             List<String> keyPoints) {
    }
}
