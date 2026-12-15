package com.interviewprephub.backend.service.ai;

import com.interviewprephub.backend.dto.ai.GenerateQuestionsResponse;
import com.interviewprephub.backend.dto.ai.ResumeDto;
import com.interviewprephub.backend.dto.ai.ResumeQuestionsRequest;
import com.interviewprephub.backend.entity.User;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface ResumeService {

    ResumeDto upload(MultipartFile file, User user);

    List<ResumeDto> list(User user);

    ResumeDto get(Long id, User user);

    void delete(Long id, User user);

    GenerateQuestionsResponse generateQuestions(Long resumeId, ResumeQuestionsRequest request, User user);
}
