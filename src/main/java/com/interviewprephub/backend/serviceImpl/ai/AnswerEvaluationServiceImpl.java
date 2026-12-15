package com.interviewprephub.backend.serviceImpl.ai;

import com.interviewprephub.backend.ai.core.AiCall;
import com.interviewprephub.backend.ai.core.AiGateway;
import com.interviewprephub.backend.ai.core.AiOperation;
import com.interviewprephub.backend.ai.core.AiResponseCacheService;
import com.interviewprephub.backend.ai.core.AiResult;
import com.interviewprephub.backend.ai.prompt.PromptSanitizer;
import com.interviewprephub.backend.dto.ai.EvaluateAnswerRequest;
import com.interviewprephub.backend.dto.ai.EvaluationDto;
import com.interviewprephub.backend.dto.ai.PageResponse;
import com.interviewprephub.backend.dto.ai.payload.CodingAnalysis;
import com.interviewprephub.backend.dto.ai.payload.EvaluationPayload;
import com.interviewprephub.backend.entity.AnswerEvaluation;
import com.interviewprephub.backend.entity.GeneratedQuestion;
import com.interviewprephub.backend.entity.SubmissionTracker;
import com.interviewprephub.backend.entity.TopicProgress;
import com.interviewprephub.backend.entity.User;
import com.interviewprephub.backend.entity.enums.QuestionType;
import com.interviewprephub.backend.exception.ResourceNotFoundException;
import com.interviewprephub.backend.repository.AnswerEvaluationRepository;
import com.interviewprephub.backend.repository.GeneratedQuestionRepository;
import com.interviewprephub.backend.repository.SubmissionTrackerRepository;
import com.interviewprephub.backend.repository.TopicProgressRepository;
import com.interviewprephub.backend.service.ai.AnswerEvaluationService;
import com.interviewprephub.backend.util.AiJson;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class AnswerEvaluationServiceImpl implements AnswerEvaluationService {

    private static final Logger log = LoggerFactory.getLogger(AnswerEvaluationServiceImpl.class);
    private static final int SOLVED_THRESHOLD = 70;

    private final AiGateway gateway;
    private final AnswerEvaluationRepository evaluations;
    private final GeneratedQuestionRepository questions;
    private final TopicProgressRepository topicProgress;
    private final SubmissionTrackerRepository submissionTracker;
    private final AiJson json;
    private final AiDtoMapper mapper;

    public AnswerEvaluationServiceImpl(AiGateway gateway, AnswerEvaluationRepository evaluations,
                                       GeneratedQuestionRepository questions, TopicProgressRepository topicProgress,
                                       SubmissionTrackerRepository submissionTracker, AiJson json, AiDtoMapper mapper) {
        this.gateway = gateway;
        this.evaluations = evaluations;
        this.questions = questions;
        this.topicProgress = topicProgress;
        this.submissionTracker = submissionTracker;
        this.json = json;
        this.mapper = mapper;
    }

    @Override
    public EvaluationDto evaluate(EvaluateAnswerRequest request, User user) {
        EvaluationContext context;
        if (request.questionId() != null) {
            GeneratedQuestion q = questions.findByIdAndUserId(request.questionId(), user.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Question not found"));
            context = new EvaluationContext(q.getId(), q.getQuestion(), request.answer(), q.getTechnology(),
                    q.getTopic(), q.getDifficulty(), q.getQuestionType(), request.language(),
                    json.readList(q.getKeyPoints()));
        } else {
            if (request.question() == null || request.question().isBlank()) {
                throw new IllegalArgumentException("Either questionId or question text is required");
            }
            context = new EvaluationContext(null, request.question().trim(), request.answer(), request.technology(),
                    request.topic(), request.difficulty(),
                    request.questionType() == null ? QuestionType.THEORETICAL : request.questionType(),
                    request.language(), List.of());
        }
        return mapper.toDto(evaluateAndStore(context, user, null));
    }

    @Override
    public AnswerEvaluation evaluateForMockInterview(EvaluationContext context, User user, Long mockSessionId) {
        return evaluateAndStore(context, user, mockSessionId);
    }

    @Override
    public PageResponse<EvaluationDto> list(User user, int page, int size) {
        return PageResponse.of(evaluations.findByUserIdOrderByCreatedAtDesc(user.getId(), PageRequest.of(page, size)),
                mapper::toDto);
    }

    @Override
    public EvaluationDto get(Long id, User user) {
        return evaluations.findByIdAndUserId(id, user.getId())
                .map(mapper::toDto)
                .orElseThrow(() -> new ResourceNotFoundException("Evaluation not found"));
    }

    private AnswerEvaluation evaluateAndStore(EvaluationContext ctx, User user, Long mockSessionId) {
        QuestionType type = ctx.questionType() == null ? QuestionType.THEORETICAL : ctx.questionType();
        String question = PromptSanitizer.untrusted(ctx.question(), 4000);
        String answer = PromptSanitizer.untrusted(ctx.answer(), 12000);
        String keyPoints = ctx.keyPoints() == null || ctx.keyPoints().isEmpty() ? "(none)"
                : ctx.keyPoints().stream().map(p -> "- " + PromptSanitizer.label(p, 300)).collect(Collectors.joining("\n"));
        if (PromptSanitizer.looksLikeInjection(ctx.answer())) {
            log.info("Possible prompt-injection content in answer from user {}", user.getId());
        }

        Map<String, String> vars = new HashMap<>();
        vars.put("questionType", type.name());
        vars.put("technology", orDefault(PromptSanitizer.label(ctx.technology(), 60), "General"));
        vars.put("topic", orDefault(PromptSanitizer.label(ctx.topic(), 120), "General"));
        vars.put("difficulty", ctx.difficulty() == null ? "UNSPECIFIED" : ctx.difficulty().name());
        vars.put("language", orDefault(PromptSanitizer.label(ctx.language(), 30), "not specified"));
        vars.put("question", question);
        vars.put("keyPoints", keyPoints);
        vars.put("answer", answer);
        vars.put("codingInstruction", type == QuestionType.CODING
                ? "This is a CODING question. Judge the solution's correctness, edge cases, time complexity and "
                + "space complexity, and fill \"codingAnalysis\" with: {\"isCorrect\": true|false, "
                + "\"edgeCasesHandled\": [], \"edgeCasesMissed\": [], \"timeComplexity\": \"\", "
                + "\"spaceComplexity\": \"\", \"optimalTimeComplexity\": \"\", \"codeQualityNotes\": []}."
                : "This is not a coding question: set \"codingAnalysis\" to null.");

        // Identical question + answer pairs are served from cache to avoid repeated paid calls.
        String cacheKey = AiResponseCacheService.sha256(type.name(), question, answer, keyPoints, vars.get("language"));
        AiResult<EvaluationPayload> result = gateway.generate(new AiCall<>(AiOperation.ANSWER_EVALUATION,
                "answer-evaluation", vars, EvaluationPayload.class, user.getEmail(), cacheKey, 0.2));
        EvaluationPayload p = result.value();

        AnswerEvaluation e = new AnswerEvaluation();
        e.setUserId(user.getId());
        e.setQuestionId(ctx.questionId());
        e.setMockSessionId(mockSessionId);
        e.setQuestionText(ctx.question());
        e.setAnswerText(ctx.answer());
        e.setTechnology(truncate(ctx.technology(), 80));
        e.setTopic(truncate(ctx.topic(), 150));
        e.setDifficulty(ctx.difficulty());
        e.setQuestionType(type);
        e.setOverallScore(p.overallScore());
        e.setCorrectnessScore(p.scores().correctness());
        e.setCompletenessScore(p.scores().completeness());
        e.setDepthScore(p.scores().technicalDepth());
        e.setClarityScore(p.scores().clarity());
        e.setRelevanceScore(p.scores().relevance());
        e.setStrengths(json.write(AiJson.clean(p.strengths(), 6, 500)));
        e.setWeaknesses(json.write(AiJson.clean(p.weaknesses(), 6, 500)));
        e.setMissingConcepts(json.write(AiJson.clean(p.missingConcepts(), 8, 200)));
        e.setImprovements(json.write(AiJson.clean(p.suggestedImprovements(), 6, 500)));
        e.setIdealAnswer(p.idealAnswer());
        e.setSummary(p.summary());
        CodingAnalysis coding = type == QuestionType.CODING ? p.codingAnalysis() : null;
        e.setCodingAnalysis(json.write(coding));
        e.setProvider(result.provider());
        e.setModel(result.model());
        AnswerEvaluation saved = evaluations.save(e);

        trackProgress(user, ctx.technology(), ctx.topic(), p.overallScore());
        return saved;
    }

    /** Keeps the existing profile charts (topic progress + daily submissions) in sync with AI practice. */
    private void trackProgress(User user, String technology, String topic, int score) {
        try {
            String userKey = user.getEmail();
            String domain = truncate(orDefault(technology, "General"), 100);
            String subdomain = truncate(orDefault(topic, "General"), 100);
            LocalDate today = LocalDate.now();

            TopicProgress tp = topicProgress.findByUserIdAndDomainAndSubdomain(userKey, domain, subdomain)
                    .orElseGet(() -> {
                        TopicProgress fresh = new TopicProgress();
                        fresh.setUserId(userKey);
                        fresh.setDomain(domain);
                        fresh.setSubdomain(subdomain);
                        return fresh;
                    });
            tp.setQuestionsAttempted(tp.getQuestionsAttempted() + 1);
            tp.setTotalSubmissions(tp.getTotalSubmissions() + 1);
            if (score >= SOLVED_THRESHOLD) {
                tp.setQuestionsSolved(tp.getQuestionsSolved() + 1);
            }
            tp.setLastAttemptDate(today);
            topicProgress.save(tp);

            SubmissionTracker tracker = submissionTracker.findByUserIdAndDate(userKey, today).orElseGet(() -> {
                SubmissionTracker t = new SubmissionTracker();
                t.setUserId(userKey);
                t.setDate(today);
                t.setSubmissionCount(0);
                return t;
            });
            tracker.setSubmissionCount(tracker.getSubmissionCount() + 1);
            submissionTracker.save(tracker);
        } catch (RuntimeException ex) {
            log.warn("Could not update progress counters for user {}: {}", user.getId(), ex.getMessage());
        }
    }

    private static String orDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        String v = value.trim();
        return v.length() <= max ? v : v.substring(0, max);
    }
}
