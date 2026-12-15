package com.interviewprephub.backend.serviceImpl.ai;

import com.interviewprephub.backend.ai.core.AiCall;
import com.interviewprephub.backend.ai.core.AiGateway;
import com.interviewprephub.backend.ai.core.AiOperation;
import com.interviewprephub.backend.ai.core.AiResult;
import com.interviewprephub.backend.ai.prompt.PromptSanitizer;
import com.interviewprephub.backend.ai.provider.AiException;
import com.interviewprephub.backend.dto.ai.MockAnswerResponse;
import com.interviewprephub.backend.dto.ai.MockSessionDto;
import com.interviewprephub.backend.dto.ai.PageResponse;
import com.interviewprephub.backend.dto.ai.StartMockInterviewRequest;
import com.interviewprephub.backend.dto.ai.SubmitMockAnswerRequest;
import com.interviewprephub.backend.dto.ai.payload.MockQuestionPayload;
import com.interviewprephub.backend.dto.ai.payload.MockReportPayload;
import com.interviewprephub.backend.entity.AnswerEvaluation;
import com.interviewprephub.backend.entity.MockInterviewSession;
import com.interviewprephub.backend.entity.MockInterviewTurn;
import com.interviewprephub.backend.entity.User;
import com.interviewprephub.backend.entity.enums.Difficulty;
import com.interviewprephub.backend.entity.enums.ExperienceLevel;
import com.interviewprephub.backend.entity.enums.InterviewStatus;
import com.interviewprephub.backend.entity.enums.QuestionType;
import com.interviewprephub.backend.exception.ConflictException;
import com.interviewprephub.backend.exception.ResourceNotFoundException;
import com.interviewprephub.backend.repository.AnswerEvaluationRepository;
import com.interviewprephub.backend.repository.MockInterviewSessionRepository;
import com.interviewprephub.backend.repository.MockInterviewTurnRepository;
import com.interviewprephub.backend.service.ai.AnswerEvaluationService;
import com.interviewprephub.backend.service.ai.MockInterviewService;
import com.interviewprephub.backend.util.AiJson;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Adaptive mock interview. Each answer is evaluated before the next question is chosen; the
 * difficulty moves up after a strong answer (>= 80) and down after a weak one (< 50).
 * AI calls are made outside database transactions; state changes are persisted atomically with
 * optimistic locking so a double-submitted answer cannot be recorded twice.
 */
@Service
public class MockInterviewServiceImpl implements MockInterviewService {

    private static final Logger log = LoggerFactory.getLogger(MockInterviewServiceImpl.class);
    static final int RAISE_DIFFICULTY_AT = 80;
    static final int LOWER_DIFFICULTY_BELOW = 50;
    private static final int MAX_ACTIVE_SESSIONS = 5;

    private final AiGateway gateway;
    private final MockInterviewSessionRepository sessions;
    private final MockInterviewTurnRepository turns;
    private final AnswerEvaluationRepository evaluations;
    private final AnswerEvaluationService evaluationService;
    private final AiDtoMapper mapper;
    private final AiJson json;
    private final TransactionTemplate tx;

    public MockInterviewServiceImpl(AiGateway gateway, MockInterviewSessionRepository sessions,
                                    MockInterviewTurnRepository turns, AnswerEvaluationRepository evaluations,
                                    AnswerEvaluationService evaluationService, AiDtoMapper mapper, AiJson json,
                                    PlatformTransactionManager transactionManager) {
        this.gateway = gateway;
        this.sessions = sessions;
        this.turns = turns;
        this.evaluations = evaluations;
        this.evaluationService = evaluationService;
        this.mapper = mapper;
        this.json = json;
        this.tx = new TransactionTemplate(transactionManager);
    }

    @Override
    public MockSessionDto start(StartMockInterviewRequest request, User user) {
        if (sessions.findByUserIdAndStatus(user.getId(), InterviewStatus.IN_PROGRESS).size() >= MAX_ACTIVE_SESSIONS) {
            throw new ConflictException("You have too many unfinished interviews. Complete or end one first.");
        }
        MockInterviewSession draft = new MockInterviewSession();
        draft.setUserId(user.getId());
        draft.setRole(PromptSanitizer.label(request.role(), 80));
        draft.setTechnology(PromptSanitizer.label(request.technology(), 60));
        draft.setExperienceLevel(request.experienceLevel() == null ? ExperienceLevel.MID : request.experienceLevel());
        draft.setInitialDifficulty(request.difficulty());
        draft.setCurrentDifficulty(request.difficulty());
        draft.setStatus(InterviewStatus.IN_PROGRESS);
        draft.setTotalQuestions(request.totalOrDefault());
        draft.setQuestionsAnswered(0);
        draft.setStartedAt(LocalDateTime.now());

        // Generate the first question before persisting, so a provider failure leaves no empty session behind.
        MockQuestionPayload first = generateQuestion(draft, List.of(), user);
        return tx.execute(status -> {
            MockInterviewSession session = sessions.save(draft);
            MockInterviewTurn turn = turns.save(newTurn(session, 1, first));
            return mapper.toDto(session, List.of(turn), true);
        });
    }

    @Override
    public MockAnswerResponse submitAnswer(Long sessionId, SubmitMockAnswerRequest request, User user) {
        MockInterviewSession session = load(sessionId, user);
        requireInProgress(session);
        List<MockInterviewTurn> history = turns.findBySessionIdOrderByTurnNumberAsc(sessionId);
        MockInterviewTurn current = history.isEmpty() ? null : history.get(history.size() - 1);
        if (current == null || !current.getId().equals(request.turnId())) {
            throw new ConflictException("This question is no longer the active question of the interview");
        }
        if (current.getAnsweredAt() != null) {
            throw new ConflictException("This question has already been answered");
        }

        AnswerEvaluation evaluation = evaluationService.evaluateForMockInterview(
                new AnswerEvaluationService.EvaluationContext(null, current.getQuestion(), request.answer(),
                        session.getTechnology(), current.getTopic(), current.getDifficulty(),
                        current.getQuestionType(), null, List.of()),
                user, sessionId);
        int score = evaluation.getOverallScore();

        String[] difficultyChange = new String[1];
        MockInterviewSession updated = tx.execute(status -> {
            MockInterviewSession s = load(sessionId, user);
            MockInterviewTurn turn = turns.findById(current.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Question not found"));
            if (turn.getAnsweredAt() != null || s.getStatus() != InterviewStatus.IN_PROGRESS) {
                throw new ConflictException("This question has already been answered");
            }
            turn.setAnswer(request.answer());
            turn.setScore(score);
            turn.setEvaluationId(evaluation.getId());
            turn.setAnsweredAt(LocalDateTime.now());
            turns.save(turn);

            int answered = s.getQuestionsAnswered() + 1;
            double previousTotal = (s.getAverageScore() == null ? 0 : s.getAverageScore()) * s.getQuestionsAnswered();
            s.setQuestionsAnswered(answered);
            s.setAverageScore(round1((previousTotal + score) / answered));
            Difficulty before = s.getCurrentDifficulty();
            Difficulty after = adapt(before, score);
            s.setCurrentDifficulty(after);
            difficultyChange[0] = after == before ? "SAME" : (after.ordinal() > before.ordinal() ? "UP" : "DOWN");
            return sessions.saveAndFlush(s); // version check guards concurrent submissions
        });

        String nextQuestionError = null;
        if (updated.getQuestionsAnswered() >= updated.getTotalQuestions()) {
            finish(updated, user);
        } else {
            try {
                appendNextQuestion(updated, user);
            } catch (AiException e) {
                log.warn("Next mock question generation failed for session {}: {}", sessionId, e.getMessage());
                nextQuestionError = "Your answer was saved, but the next question could not be generated: "
                        + e.getMessage();
            }
        }
        MockSessionDto sessionDto = get(sessionId, user);
        return new MockAnswerResponse(mapper.toDto(evaluation), difficultyChange[0], sessionDto, nextQuestionError);
    }

    @Override
    public MockSessionDto nextQuestion(Long sessionId, User user) {
        MockInterviewSession session = load(sessionId, user);
        requireInProgress(session);
        List<MockInterviewTurn> history = turns.findBySessionIdOrderByTurnNumberAsc(sessionId);
        if (!history.isEmpty() && history.get(history.size() - 1).getAnsweredAt() == null) {
            throw new ConflictException("The current question has not been answered yet");
        }
        if (session.getQuestionsAnswered() >= session.getTotalQuestions()) {
            throw new ConflictException("All questions have been answered; complete the interview to get the report");
        }
        appendNextQuestion(session, user);
        return get(sessionId, user);
    }

    @Override
    public MockSessionDto complete(Long sessionId, User user) {
        MockInterviewSession session = load(sessionId, user);
        if (session.getStatus() == InterviewStatus.IN_PROGRESS) {
            if (session.getQuestionsAnswered() == 0) {
                tx.executeWithoutResult(status -> {
                    MockInterviewSession s = load(sessionId, user);
                    s.setStatus(InterviewStatus.ABANDONED);
                    s.setCompletedAt(LocalDateTime.now());
                    sessions.save(s);
                });
            } else {
                finish(session, user);
            }
        }
        return get(sessionId, user);
    }

    @Override
    public MockSessionDto get(Long sessionId, User user) {
        MockInterviewSession session = load(sessionId, user);
        return mapper.toDto(session, turns.findBySessionIdOrderByTurnNumberAsc(sessionId), true);
    }

    @Override
    public PageResponse<MockSessionDto> list(User user, int page, int size) {
        return PageResponse.of(sessions.findByUserIdOrderByStartedAtDesc(user.getId(), PageRequest.of(page, size)),
                s -> mapper.toDto(s, null, false));
    }

    // ------------------------------------------------------------------ internals

    static Difficulty adapt(Difficulty current, int score) {
        if (score >= RAISE_DIFFICULTY_AT) {
            return current.harder();
        }
        if (score < LOWER_DIFFICULTY_BELOW) {
            return current.easier();
        }
        return current;
    }

    private void appendNextQuestion(MockInterviewSession session, User user) {
        List<MockInterviewTurn> history = turns.findBySessionIdOrderByTurnNumberAsc(session.getId());
        MockQuestionPayload next = generateQuestion(session, history, user);
        tx.executeWithoutResult(status -> {
            MockInterviewSession fresh = load(session.getId(), user);
            List<MockInterviewTurn> latest = turns.findBySessionIdOrderByTurnNumberAsc(session.getId());
            boolean pending = !latest.isEmpty() && latest.get(latest.size() - 1).getAnsweredAt() == null;
            if (fresh.getStatus() != InterviewStatus.IN_PROGRESS || pending) {
                return; // another request already advanced the interview
            }
            turns.save(newTurn(fresh, latest.size() + 1, next));
        });
    }

    private MockQuestionPayload generateQuestion(MockInterviewSession session, List<MockInterviewTurn> history,
                                                 User user) {
        String historyText = history.isEmpty() ? "(no questions asked yet)" : history.stream()
                .map(t -> "Q" + t.getTurnNumber() + " [" + Objects.toString(t.getTopic(), "general") + ", "
                        + t.getDifficulty() + "] score=" + (t.getScore() == null ? "n/a" : t.getScore()) + ": "
                        + PromptSanitizer.label(t.getQuestion(), 300))
                .collect(Collectors.joining("\n"));
        Map<String, String> vars = new HashMap<>();
        vars.put("role", session.getRole());
        vars.put("technology", session.getTechnology());
        vars.put("experienceLevel", session.getExperienceLevel().name());
        vars.put("turnNumber", String.valueOf(history.size() + 1));
        vars.put("totalQuestions", String.valueOf(session.getTotalQuestions()));
        vars.put("difficulty", session.getCurrentDifficulty().name());
        vars.put("history", historyText);
        AiResult<MockQuestionPayload> result = gateway.generate(new AiCall<>(AiOperation.MOCK_INTERVIEW_QUESTION,
                "mock-interview-question", vars, MockQuestionPayload.class, user.getEmail(), null, 0.9));
        return result.value();
    }

    private MockInterviewTurn newTurn(MockInterviewSession session, int number, MockQuestionPayload payload) {
        MockInterviewTurn turn = new MockInterviewTurn();
        turn.setSessionId(session.getId());
        turn.setTurnNumber(number);
        turn.setQuestion(payload.question().trim());
        turn.setQuestionType(AiEnums.questionType(payload.type(), QuestionType.THEORETICAL));
        turn.setTopic(payload.topic() == null ? null : PromptSanitizer.label(payload.topic(), 150));
        turn.setDifficulty(session.getCurrentDifficulty());
        turn.setAskedAt(LocalDateTime.now());
        return turn;
    }

    private void finish(MockInterviewSession session, User user) {
        List<MockInterviewTurn> answered = turns.findBySessionIdOrderByTurnNumberAsc(session.getId()).stream()
                .filter(t -> t.getAnsweredAt() != null).toList();
        Map<Long, AnswerEvaluation> evals = evaluations.findByIdIn(answered.stream()
                        .map(MockInterviewTurn::getEvaluationId).filter(Objects::nonNull).toList())
                .stream().collect(Collectors.toMap(AnswerEvaluation::getId, Function.identity()));
        double average = round1(answered.stream().mapToInt(t -> t.getScore() == null ? 0 : t.getScore())
                .average().orElse(0));

        MockReportPayload report;
        try {
            report = aiReport(session, answered, evals, average, user).withServerFields(average, "AI");
        } catch (AiException e) {
            log.warn("AI report failed for session {}, using aggregate report: {}", session.getId(), e.getMessage());
            report = aggregateReport(answered, evals, average);
        }
        MockReportPayload finalReport = report;
        tx.executeWithoutResult(status -> {
            MockInterviewSession s = load(session.getId(), user);
            if (s.getStatus() != InterviewStatus.IN_PROGRESS) {
                return;
            }
            s.setStatus(InterviewStatus.COMPLETED);
            s.setCompletedAt(LocalDateTime.now());
            s.setAverageScore(average);
            s.setReport(json.write(finalReport));
            sessions.save(s);
        });
    }

    private MockReportPayload aiReport(MockInterviewSession session, List<MockInterviewTurn> answered,
                                       Map<Long, AnswerEvaluation> evals, double average, User user) {
        String results = answered.stream().map(t -> {
            AnswerEvaluation e = evals.get(t.getEvaluationId());
            String detail = e == null ? "" : " | strengths: " + String.join("; ", json.readList(e.getStrengths()))
                    + " | weaknesses: " + String.join("; ", json.readList(e.getWeaknesses()))
                    + " | missing: " + String.join("; ", json.readList(e.getMissingConcepts()));
            return "Q" + t.getTurnNumber() + " [" + Objects.toString(t.getTopic(), "general") + ", " + t.getDifficulty()
                    + "] score=" + t.getScore() + ": " + PromptSanitizer.label(t.getQuestion(), 300)
                    + PromptSanitizer.label(detail, 1200);
        }).collect(Collectors.joining("\n"));
        Map<String, String> vars = new HashMap<>();
        vars.put("role", session.getRole());
        vars.put("technology", session.getTechnology());
        vars.put("experienceLevel", session.getExperienceLevel().name());
        vars.put("answered", String.valueOf(answered.size()));
        vars.put("totalQuestions", String.valueOf(session.getTotalQuestions()));
        vars.put("averageScore", String.valueOf(average));
        vars.put("results", results);
        return gateway.generate(new AiCall<>(AiOperation.MOCK_INTERVIEW_REPORT, "mock-interview-report", vars,
                MockReportPayload.class, user.getEmail(), null, 0.3)).value();
    }

    /** Deterministic report built from stored evaluations when the AI provider is unavailable. */
    MockReportPayload aggregateReport(List<MockInterviewTurn> answered, Map<Long, AnswerEvaluation> evals,
                                      double average) {
        List<AnswerEvaluation> list = answered.stream().map(t -> evals.get(t.getEvaluationId()))
                .filter(Objects::nonNull).toList();
        Map<String, List<Integer>> byTopic = new LinkedHashMap<>();
        for (MockInterviewTurn t : answered) {
            byTopic.computeIfAbsent(Objects.toString(t.getTopic(), "General"), k -> new ArrayList<>())
                    .add(t.getScore() == null ? 0 : t.getScore());
        }
        List<MockReportPayload.TopicScore> breakdown = byTopic.entrySet().stream()
                .map(e -> new MockReportPayload.TopicScore(e.getKey(),
                        round1(e.getValue().stream().mapToInt(Integer::intValue).average().orElse(0)), null))
                .toList();
        List<String> missing = topN(list.stream().flatMap(e -> json.readList(e.getMissingConcepts()).stream()), 6);
        String summary = String.format(Locale.ROOT,
                "You answered %d question(s) with an average score of %.1f/100. %s",
                answered.size(), average, average >= 70
                        ? "Overall a solid performance; focus on depth in the weaker topics below."
                        : "Focus on the missing concepts and weaker topics below before your next attempt.");
        return new MockReportPayload(average, summary,
                topN(list.stream().flatMap(e -> json.readList(e.getStrengths()).stream()), 5),
                topN(list.stream().flatMap(e -> json.readList(e.getWeaknesses()).stream()), 5),
                missing.stream().map(c -> "Review: " + c).toList(),
                breakdown, recommendation(average), "AGGREGATE");
    }

    static String recommendation(double average) {
        if (average >= 85) return "STRONG_HIRE";
        if (average >= 70) return "HIRE";
        if (average >= 60) return "LEAN_HIRE";
        if (average >= 45) return "LEAN_NO_HIRE";
        return "NO_HIRE";
    }

    private static List<String> topN(java.util.stream.Stream<String> items, int n) {
        Map<String, Long> counts = items.filter(s -> s != null && !s.isBlank())
                .collect(Collectors.groupingBy(String::trim, LinkedHashMap::new, Collectors.counting()));
        return counts.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(n).map(Map.Entry::getKey).toList();
    }

    private MockInterviewSession load(Long id, User user) {
        return sessions.findByIdAndUserId(id, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Interview session not found"));
    }

    private static void requireInProgress(MockInterviewSession session) {
        if (session.getStatus() != InterviewStatus.IN_PROGRESS) {
            throw new ConflictException("This interview is already " + session.getStatus().name().toLowerCase(Locale.ROOT));
        }
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
