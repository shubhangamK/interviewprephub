package com.interviewprephub.backend.service.ai;

import com.interviewprephub.backend.dto.ai.GenerateQuestionsRequest;
import com.interviewprephub.backend.dto.ai.GenerateQuestionsResponse;
import com.interviewprephub.backend.dto.ai.GeneratedQuestionDto;
import com.interviewprephub.backend.dto.ai.PageResponse;
import com.interviewprephub.backend.entity.User;
import com.interviewprephub.backend.entity.enums.QuestionSource;

public interface QuestionGenerationService {

    GenerateQuestionsResponse generate(GenerateQuestionsRequest request, User user);

    PageResponse<GeneratedQuestionDto> list(User user, String technology, QuestionSource source, int page, int size);

    GeneratedQuestionDto get(Long id, User user);
}
