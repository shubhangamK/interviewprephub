package com.interviewprephub.backend.service.ai;

import com.interviewprephub.backend.dto.ai.MockAnswerResponse;
import com.interviewprephub.backend.dto.ai.MockSessionDto;
import com.interviewprephub.backend.dto.ai.PageResponse;
import com.interviewprephub.backend.dto.ai.StartMockInterviewRequest;
import com.interviewprephub.backend.dto.ai.SubmitMockAnswerRequest;
import com.interviewprephub.backend.entity.User;

public interface MockInterviewService {

    MockSessionDto start(StartMockInterviewRequest request, User user);

    MockAnswerResponse submitAnswer(Long sessionId, SubmitMockAnswerRequest request, User user);

    MockSessionDto nextQuestion(Long sessionId, User user);

    MockSessionDto complete(Long sessionId, User user);

    MockSessionDto get(Long sessionId, User user);

    PageResponse<MockSessionDto> list(User user, int page, int size);
}
