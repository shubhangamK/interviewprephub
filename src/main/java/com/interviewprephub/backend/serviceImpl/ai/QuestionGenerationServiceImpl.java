package com.interviewprephub.backend.serviceImpl.ai;

import com.interviewprephub.backend.ai.core.AiCall;
import com.interviewprephub.backend.ai.core.AiGateway;
import com.interviewprephub.backend.ai.core.AiOperation;
import com.interviewprephub.backend.ai.core.AiResult;
import com.interviewprephub.backend.ai.prompt.PromptSanitizer;
import com.interviewprephub.backend.dto.ai.GenerateQuestionsRequest;
import com.interviewprephub.backend.dto.ai.GenerateQuestionsResponse;
import com.interviewprephub.backend.dto.ai.GeneratedQuestionDto;
import com.interviewprephub.backend.dto.ai.PageResponse;
import com.interviewprephub.backend.dto.ai.payload.GeneratedQuestionsPayload;
import com.interviewprephub.backend.entity.User;
import com.interviewprephub.backend.entity.enums.QuestionSource;
import com.interviewprephub.backend.entity.enums.QuestionType;
import com.interviewprephub.backend.exception.ResourceNotFoundException;
import com.interviewprephub.backend.repository.GeneratedQuestionRepository;
import com.interviewprephub.backend.repository.QuestionBankRepository;
import com.interviewprephub.backend.service.ai.QuestionGenerationService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class QuestionGenerationServiceImpl implements QuestionGenerationService {

    private static final int AVOID_FROM_HISTORY = 30;
    private static final int AVOID_FROM_BANK = 20;

    private final AiGateway gateway;
    private final GeneratedQuestionRepository repository;
    private final QuestionBankRepository questionBank;
    private final GeneratedQuestionWriter writer;
    private final AiDtoMapper mapper;

    public QuestionGenerationServiceImpl(AiGateway gateway, GeneratedQuestionRepository repository,
                                         QuestionBankRepository questionBank, GeneratedQuestionWriter writer,
                                         AiDtoMapper mapper) {
        this.gateway = gateway;
        this.repository = repository;
        this.questionBank = questionBank;
        this.writer = writer;
        this.mapper = mapper;
    }

    @Override
    public GenerateQuestionsResponse generate(GenerateQuestionsRequest request, User user) {
        String technology = PromptSanitizer.label(request.technology(), 60);
        String topic = request.topic() == null || request.topic().isBlank()
                ? "General" : PromptSanitizer.label(request.topic(), 120);
        int count = request.countOrDefault();
        List<QuestionType> types = request.typesOrDefault();

        Map<String, String> vars = new HashMap<>();
        vars.put("count", String.valueOf(count));
        vars.put("technology", technology);
        vars.put("topic", topic);
        vars.put("difficulty", request.difficulty().name());
        vars.put("experienceLevel", request.experienceLevel().name());
        vars.put("questionTypes", types.stream().map(Enum::name).collect(Collectors.joining(", ")));
        vars.put("avoidList", avoidList(user.getId(), technology));

        AiResult<GeneratedQuestionsPayload> result = gateway.generate(new AiCall<>(
                AiOperation.QUESTION_GENERATION, "question-generation", vars, GeneratedQuestionsPayload.class,
                user.getEmail(), null, 0.8));

        GeneratedQuestionWriter.WriteResult written = writer.persist(user.getId(), result.value().questions(),
                new GeneratedQuestionWriter.Defaults(technology, topic, request.difficulty(),
                        request.experienceLevel(), types.get(0), QuestionSource.GENERATED, null),
                count);

        return new GenerateQuestionsResponse(written.saved().stream().map(mapper::toDto).toList(), count,
                written.duplicatesSkipped(), result.provider(), result.model());
    }

    @Override
    public PageResponse<GeneratedQuestionDto> list(User user, String technology, QuestionSource source, int page, int size) {
        String tech = technology == null || technology.isBlank() ? null : technology.trim();
        return PageResponse.of(repository.search(user.getId(), tech, source, PageRequest.of(page, size)), mapper::toDto);
    }

    @Override
    public GeneratedQuestionDto get(Long id, User user) {
        return repository.findByIdAndUserId(id, user.getId())
                .map(mapper::toDto)
                .orElseThrow(() -> new ResourceNotFoundException("Question not found"));
    }

    private String avoidList(Long userId, String technology) {
        List<String> avoid = new ArrayList<>(repository.recentQuestionTexts(userId, technology,
                PageRequest.of(0, AVOID_FROM_HISTORY)));
        avoid.addAll(questionBank.findQuestionTexts(technology, PageRequest.of(0, AVOID_FROM_BANK)));
        if (avoid.isEmpty()) {
            return "(none)";
        }
        return avoid.stream()
                .map(q -> "- " + PromptSanitizer.label(q, 250))
                .distinct()
                .collect(Collectors.joining("\n"));
    }
}
