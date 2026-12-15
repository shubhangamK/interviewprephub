package com.interviewprephub.backend.serviceImpl.ai;

import com.interviewprephub.backend.ai.core.AiCall;
import com.interviewprephub.backend.ai.core.AiGateway;
import com.interviewprephub.backend.ai.core.AiOperation;
import com.interviewprephub.backend.ai.prompt.PromptSanitizer;
import com.interviewprephub.backend.dto.ai.GeneratedQuestionDto;
import com.interviewprephub.backend.dto.ai.InsightsDto;
import com.interviewprephub.backend.dto.ai.ProgressDto;
import com.interviewprephub.backend.dto.ai.RoadmapDto;
import com.interviewprephub.backend.dto.ai.RoadmapRequest;
import com.interviewprephub.backend.dto.ai.payload.RoadmapPayload;
import com.interviewprephub.backend.entity.AnswerEvaluation;
import com.interviewprephub.backend.entity.LearningRoadmap;
import com.interviewprephub.backend.entity.MockInterviewSession;
import com.interviewprephub.backend.entity.User;
import com.interviewprephub.backend.entity.enums.InterviewStatus;
import com.interviewprephub.backend.exception.ResourceNotFoundException;
import com.interviewprephub.backend.repository.AnswerEvaluationRepository;
import com.interviewprephub.backend.repository.GeneratedQuestionRepository;
import com.interviewprephub.backend.repository.LearningRoadmapRepository;
import com.interviewprephub.backend.repository.MockInterviewSessionRepository;
import com.interviewprephub.backend.service.ai.RecommendationService;
import com.interviewprephub.backend.util.AiJson;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Personalised recommendations. Insights and progress are computed deterministically from stored
 * evaluations and interviews (no AI cost); only the roadmap uses the model, fed with those insights.
 */
@Service
public class RecommendationServiceImpl implements RecommendationService {

    static final double WEAK_BELOW = 60.0;
    static final double STRONG_FROM = 80.0;
    private static final int PRACTICE_THRESHOLD = 70;

    private final AiGateway gateway;
    private final AnswerEvaluationRepository evaluations;
    private final MockInterviewSessionRepository sessions;
    private final GeneratedQuestionRepository questions;
    private final LearningRoadmapRepository roadmaps;
    private final AiDtoMapper mapper;
    private final AiJson json;

    public RecommendationServiceImpl(AiGateway gateway, AnswerEvaluationRepository evaluations,
                                     MockInterviewSessionRepository sessions, GeneratedQuestionRepository questions,
                                     LearningRoadmapRepository roadmaps, AiDtoMapper mapper, AiJson json) {
        this.gateway = gateway;
        this.evaluations = evaluations;
        this.sessions = sessions;
        this.questions = questions;
        this.roadmaps = roadmaps;
        this.mapper = mapper;
        this.json = json;
    }

    @Override
    public InsightsDto insights(User user) {
        List<AnswerEvaluation> history = evaluations.findByUserIdAndCreatedAtAfterOrderByCreatedAtAsc(
                user.getId(), LocalDateTime.now().minusDays(365));

        Map<String, List<AnswerEvaluation>> groups = new LinkedHashMap<>();
        for (AnswerEvaluation e : history) {
            groups.computeIfAbsent(key(e), k -> new ArrayList<>()).add(e);
        }
        List<InsightsDto.TopicPerformance> topics = groups.values().stream()
                .map(RecommendationServiceImpl::performance)
                .sorted(Comparator.comparingDouble(InsightsDto.TopicPerformance::averageScore))
                .toList();
        List<InsightsDto.TopicPerformance> weak = topics.stream()
                .filter(t -> t.averageScore() < WEAK_BELOW || "DECLINING".equals(t.trend()))
                .limit(8).toList();
        List<InsightsDto.TopicPerformance> strong = topics.stream()
                .filter(t -> t.averageScore() >= STRONG_FROM)
                .sorted(Comparator.comparingDouble(InsightsDto.TopicPerformance::averageScore).reversed())
                .limit(8).toList();

        List<InsightsDto.ConceptGap> gaps = conceptGaps(history);

        List<MockInterviewSession> completed = sessions.findByUserIdAndStatus(user.getId(), InterviewStatus.COMPLETED);
        Double mockAverage = completed.isEmpty() ? null : round1(completed.stream()
                .filter(s -> s.getAverageScore() != null).mapToDouble(MockInterviewSession::getAverageScore)
                .average().orElse(0));

        Set<String> weakTech = weak.stream().map(t -> t.technology().toLowerCase(Locale.ROOT))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        List<GeneratedQuestionDto> practice = weakTech.isEmpty() ? List.of()
                : questions.findPracticeCandidates(user.getId(), weakTech, PRACTICE_THRESHOLD, PageRequest.of(0, 6))
                .stream().map(mapper::toDto).toList();

        List<String> recommendedTopics = new ArrayList<>();
        weak.forEach(t -> recommendedTopics.add(t.technology() + " – " + t.topic()));
        gaps.stream().limit(5).forEach(g -> recommendedTopics.add(g.concept()));

        Double overall = history.isEmpty() ? null
                : round1(history.stream().mapToInt(AnswerEvaluation::getOverallScore).average().orElse(0));
        return new InsightsDto(history.size(), overall, completed.size(), mockAverage, topics, weak, strong, gaps,
                practice, recommendedTopics.stream().distinct().limit(10).toList());
    }

    @Override
    public RoadmapDto generateRoadmap(RoadmapRequest request, User user) {
        int weeks = request.weeks() == null ? 4 : request.weeks();
        int hours = request.hoursPerWeek() == null ? 8 : request.hoursPerWeek();
        String role = request.targetRole() == null || request.targetRole().isBlank()
                ? "Software Engineer" : PromptSanitizer.label(request.targetRole(), 80);

        InsightsDto insights = insights(user);
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("answersEvaluated", insights.totalEvaluations());
        snapshot.put("averageScore", insights.averageScore());
        snapshot.put("completedMockInterviews", insights.completedMockInterviews());
        snapshot.put("averageMockInterviewScore", insights.averageMockScore());
        snapshot.put("weakTopics", insights.weakTopics().stream().map(this::compact).toList());
        snapshot.put("strongTopics", insights.strongTopics().stream().map(this::compact).toList());
        snapshot.put("allTopics", insights.topics().stream().limit(20).map(this::compact).toList());
        snapshot.put("frequentMissingConcepts", insights.frequentMissingConcepts());
        if (insights.totalEvaluations() == 0) {
            snapshot.put("note", "No practice history yet: build a foundational plan for the target role.");
        }
        String snapshotJson = json.write(snapshot);

        Map<String, String> vars = new HashMap<>();
        vars.put("targetRole", role);
        vars.put("weeks", String.valueOf(weeks));
        vars.put("hoursPerWeek", String.valueOf(hours));
        vars.put("insights", PromptSanitizer.untrusted(snapshotJson, 8000));
        RoadmapPayload payload = gateway.generate(new AiCall<>(AiOperation.LEARNING_ROADMAP, "learning-roadmap", vars,
                RoadmapPayload.class, user.getEmail(), null, 0.5)).value();
        if (payload.weeks().size() > weeks) {
            payload = new RoadmapPayload(payload.summary(), payload.focusAreas(), payload.weeks().subList(0, weeks),
                    payload.dailyHabits());
        }

        LearningRoadmap roadmap = new LearningRoadmap();
        roadmap.setUserId(user.getId());
        roadmap.setTargetRole(role);
        roadmap.setWeeks(weeks);
        roadmap.setHoursPerWeek(hours);
        roadmap.setInsightsSnapshot(snapshotJson);
        roadmap.setRoadmapJson(json.write(payload));
        return toDto(roadmaps.save(roadmap));
    }

    @Override
    public RoadmapDto latestRoadmap(User user) {
        return roadmaps.findFirstByUserIdOrderByCreatedAtDesc(user.getId())
                .map(this::toDto)
                .orElseThrow(() -> new ResourceNotFoundException("No roadmap generated yet"));
    }

    @Override
    public ProgressDto progress(User user, int days) {
        LocalDateTime since = LocalDate.now().minusDays(days - 1L).atStartOfDay();
        Map<LocalDate, List<Integer>> byDay = new TreeMap<>();
        for (AnswerEvaluation e : evaluations.findByUserIdAndCreatedAtAfterOrderByCreatedAtAsc(user.getId(), since)) {
            byDay.computeIfAbsent(e.getCreatedAt().toLocalDate(), d -> new ArrayList<>()).add(e.getOverallScore());
        }
        List<ProgressDto.DailyPoint> daily = byDay.entrySet().stream()
                .map(en -> new ProgressDto.DailyPoint(en.getKey(), en.getValue().size(),
                        round1(en.getValue().stream().mapToInt(Integer::intValue).average().orElse(0))))
                .toList();
        List<ProgressDto.MockPoint> mocks = sessions.findByUserIdAndStatusAndCompletedAtAfterOrderByCompletedAtAsc(
                        user.getId(), InterviewStatus.COMPLETED, since).stream()
                .map(s -> new ProgressDto.MockPoint(s.getId(), s.getCompletedAt().toLocalDate(), s.getTechnology(),
                        s.getAverageScore()))
                .toList();
        return new ProgressDto(days, daily, mocks);
    }

    // ------------------------------------------------------------------ helpers

    private static String key(AnswerEvaluation e) {
        String tech = e.getTechnology() == null || e.getTechnology().isBlank() ? "General" : e.getTechnology().trim();
        String topic = e.getTopic() == null || e.getTopic().isBlank() ? "General" : e.getTopic().trim();
        return tech.toLowerCase(Locale.ROOT) + "\u0000" + topic.toLowerCase(Locale.ROOT);
    }

    static InsightsDto.TopicPerformance performance(List<AnswerEvaluation> group) {
        AnswerEvaluation latest = group.get(group.size() - 1);
        double avg = group.stream().mapToInt(AnswerEvaluation::getOverallScore).average().orElse(0);
        String trend = "NEW";
        if (group.size() >= 2) {
            int split = Math.max(1, group.size() - 3);
            double recent = group.subList(split, group.size()).stream()
                    .mapToInt(AnswerEvaluation::getOverallScore).average().orElse(0);
            double earlier = group.subList(0, split).stream()
                    .mapToInt(AnswerEvaluation::getOverallScore).average().orElse(recent);
            trend = recent - earlier >= 5 ? "IMPROVING" : (earlier - recent >= 5 ? "DECLINING" : "STABLE");
        }
        String tech = latest.getTechnology() == null || latest.getTechnology().isBlank() ? "General" : latest.getTechnology();
        String topic = latest.getTopic() == null || latest.getTopic().isBlank() ? "General" : latest.getTopic();
        return new InsightsDto.TopicPerformance(tech, topic, group.size(), round1(avg), latest.getOverallScore(), trend,
                latest.getCreatedAt().toLocalDate());
    }

    private List<InsightsDto.ConceptGap> conceptGaps(List<AnswerEvaluation> history) {
        Map<String, String> display = new HashMap<>();
        Map<String, Integer> counts = new HashMap<>();
        int from = Math.max(0, history.size() - 50);
        for (AnswerEvaluation e : history.subList(from, history.size())) {
            for (String concept : json.readList(e.getMissingConcepts())) {
                String k = concept.trim().toLowerCase(Locale.ROOT);
                if (k.isEmpty()) {
                    continue;
                }
                display.putIfAbsent(k, concept.trim());
                counts.merge(k, 1, Integer::sum);
            }
        }
        return counts.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .limit(10)
                .map(en -> new InsightsDto.ConceptGap(display.get(en.getKey()), en.getValue()))
                .toList();
    }

    private Map<String, Object> compact(InsightsDto.TopicPerformance t) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("technology", t.technology());
        m.put("topic", t.topic());
        m.put("attempts", t.attempts());
        m.put("averageScore", t.averageScore());
        m.put("trend", t.trend());
        return m;
    }

    private RoadmapDto toDto(LearningRoadmap r) {
        return new RoadmapDto(r.getId(), r.getTargetRole(), r.getWeeks(), r.getHoursPerWeek(),
                json.read(r.getRoadmapJson(), RoadmapPayload.class), r.getCreatedAt());
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
