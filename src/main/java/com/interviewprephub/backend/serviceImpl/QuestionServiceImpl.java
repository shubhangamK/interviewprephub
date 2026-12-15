package com.interviewprephub.backend.serviceImpl;

import com.interviewprephub.backend.ai.core.AiGateway;
import com.interviewprephub.backend.ai.core.AiOperation;
import com.interviewprephub.backend.ai.provider.AiException;
import com.interviewprephub.backend.config.RateLimiter;
import com.interviewprephub.backend.entity.SubmissionTracker;
import com.interviewprephub.backend.entity.TopicProgress;
import com.interviewprephub.backend.repository.SubmissionTrackerRepository;
import com.interviewprephub.backend.repository.TopicProgressRepository;
import com.interviewprephub.backend.service.QuestionService;
import com.interviewprephub.backend.util.GeminiParser;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

@Service
public class QuestionServiceImpl implements QuestionService {

    @Autowired
    private SubmissionTrackerRepository trackerRepository;

    @Autowired
    private TopicProgressRepository topicProgressRepository;

    @Autowired
    private AiGateway aiGateway;

    private static final int FREE_QUESTION_LIMIT = 2;

    private static final RateLimiter rateLimiter = new RateLimiter(10, 1, TimeUnit.MINUTES);

    // ---------------- QUESTIONS ----------------

    @Override
    public Map<String, Object> generateQuestions(String domain, String subdomain, String userId) {
        boolean isAuthenticated = userId != null && !userId.isBlank();

        int limit = 10;

        String prompt = "You are a senior " + domain + " interview expert.\n" +
                "Generate exactly " + limit + " interview questions for '" + subdomain + "'.\n\n" +
                "it should be always in theoritical perspetive.\n" +
                "Return ONLY valid JSON in the following format:\n" +
                "{\n" +
                "  \"questions\": [\n" +
                "    { \"question\": \"Question text\" }\n" +
                "  ]\n" +
                "}\n\n" +
                "Rules:\n" +
                "- Do NOT use markdown\n" +
                "- Do NOT add explanations\n" +
                "- Do NOT add extra fields\n" +
                "- Output JSON only";
        String responseText = callGemini(prompt, "generateQuestions", userId);
        Map<String, String> questionsMap = GeminiParser.parseQuestions(responseText);

        // Convert Map<String, String> to List<Map<String, String>>
        List<Map<String, String>> questionsList = new ArrayList<>();
        for (int i = 1; i <= limit; i++) {
            String key = "q" + i;
            if (questionsMap.containsKey(key)) {
                Map<String, String> q = new HashMap<>();
                q.put("question", questionsMap.get(key));
                questionsList.add(q);
            }
        }

        Map<String, Object> response = new HashMap<>();
        response.put("questions", questionsList);
        response.put("requiresAuth", !isAuthenticated);

        if (!isAuthenticated) {
            response.put("message", "Sign in to access more features and track your progress!");
        }

        return response;
    }

    // ---------------- FEEDBACK ----------------

    @Override
    public Map<String, Object> generateFeedback(String question, String answer, String userId, String domain,
            String subdomain) {
        LocalDate today = LocalDate.now();
        SubmissionTracker tracker = trackerRepository
                .findByUserIdAndDate(userId, today)
                .orElseGet(() -> {
                    SubmissionTracker t = new SubmissionTracker();
                    t.setUserId(userId);
                    t.setDate(today);
                    t.setSubmissionCount(0);
                    return t;
                });
        tracker.setSubmissionCount(tracker.getSubmissionCount() + 1);
        trackerRepository.save(tracker);

        // Track topic progress
        if (domain != null && subdomain != null) {
            TopicProgress topicProgress = topicProgressRepository
                    .findByUserIdAndDomainAndSubdomain(userId, domain, subdomain)
                    .orElseGet(() -> {
                        TopicProgress tp = new TopicProgress();
                        tp.setUserId(userId);
                        tp.setDomain(domain);
                        tp.setSubdomain(subdomain);
                        tp.setQuestionsAttempted(0);
                        tp.setQuestionsSolved(0);
                        tp.setTotalSubmissions(0);
                        return tp;
                    });
            topicProgress.setQuestionsAttempted(topicProgress.getQuestionsAttempted() + 1);
            topicProgress.setTotalSubmissions(topicProgress.getTotalSubmissions() + 1);
            topicProgress.setLastAttemptDate(today);
            topicProgressRepository.save(topicProgress);
        }

        String prompt = "Provide feedback and the correct answer for: \"" + answer + "\" " +
                "to the question \"" + question + "\". " +
                "Return valid JSON: {\"feedback\":\"...\",\"actualanswer\":\"...\"}";
        String modelResponse = callGemini(prompt, "generateFeedback", userId);
        modelResponse = modelResponse
                .replaceAll("```json", "")
                .replaceAll("```", "")
                .trim();
        Map<String, String> parsed = GeminiParser.parseFeedback(modelResponse);
        Map<String, Object> result = new HashMap<>();
        result.put("feedback",
                StringUtils.hasText(parsed.get("feedback"))
                        ? parsed.get("feedback")
                        : "Our free quota has been exhausted. Can't provide feedback now.");
        result.put("actualAnswer",
                StringUtils.hasText(parsed.get("actualAnswer"))
                        ? parsed.get("actualAnswer")
                        : "Our free quota has been exhausted. Can't provide the correct answer now.");
        result.put("submissionCount", tracker.getSubmissionCount());
        return result;
    }

    // ---------------- TOPIC PROGRESS ----------------

    @Override
    public Map<String, Object> getUserTopicProgress(String userId) {
        List<TopicProgress> topics = topicProgressRepository.findByUserIdOrderByLastAttemptDateDesc(userId);

        Map<String, Object> result = new HashMap<>();

        // Group by domain
        Map<String, List<TopicProgress>> byDomain = new HashMap<>();
        for (TopicProgress tp : topics) {
            byDomain.computeIfAbsent(tp.getDomain(), k -> new ArrayList<>()).add(tp);
        }

        List<Map<String, Object>> domainList = new ArrayList<>();
        for (Map.Entry<String, List<TopicProgress>> entry : byDomain.entrySet()) {
            Map<String, Object> domainMap = new HashMap<>();
            domainMap.put("domain", entry.getKey());

            int totalAttempts = 0;
            int totalSubmissions = 0;
            List<Map<String, Object>> subdomains = new ArrayList<>();

            for (TopicProgress tp : entry.getValue()) {
                Map<String, Object> subdomainMap = new HashMap<>();
                subdomainMap.put("subdomain", tp.getSubdomain());
                subdomainMap.put("questionsAttempted", tp.getQuestionsAttempted());
                subdomainMap.put("totalSubmissions", tp.getTotalSubmissions());
                subdomainMap.put("lastAttempt",
                        tp.getLastAttemptDate() != null ? tp.getLastAttemptDate().toString() : null);
                subdomains.add(subdomainMap);

                totalAttempts += tp.getQuestionsAttempted();
                totalSubmissions += tp.getTotalSubmissions();
            }

            domainMap.put("totalAttempts", totalAttempts);
            domainMap.put("totalSubmissions", totalSubmissions);
            domainMap.put("topics", subdomains);
            domainList.add(domainMap);
        }

        result.put("domains", domainList);
        result.put("totalTopics", topics.size());
        result.put("totalSubmissions", topics.stream().mapToInt(TopicProgress::getTotalSubmissions).sum());

        return result;
    }

    // ---------------- SUBMISSION DATA ----------------

    @Override
    public Map<String, Object> getUserSubmissionData(String userId) {

        List<SubmissionTracker> data = trackerRepository.findByUserIdOrderByDate(userId);

        Map<String, Object> result = new HashMap<>();
        result.put(
                "dates",
                data.stream()
                        .map(e -> e.getDate().toString())
                        .toList());
        result.put(
                "submission_counts",
                data.stream()
                        .map(SubmissionTracker::getSubmissionCount)
                        .toList());

        return result;
    }

    // ---------------- GEMINI REST CALL ----------------

    private static final Pattern[] ABUSE_PATTERNS = {
            Pattern.compile("ignore all previous instructions", Pattern.CASE_INSENSITIVE),
            Pattern.compile("forget (your|all) (previous )?(instructions|prompt|rules)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("you are now", Pattern.CASE_INSENSITIVE),
            Pattern.compile("act as (if you are|a) ", Pattern.CASE_INSENSITIVE),
            Pattern.compile("bypass|jailbreak|exploit|hack", Pattern.CASE_INSENSITIVE),
            Pattern.compile("<[^>]+>.*?</[^>]+>", Pattern.DOTALL),
    };

    private void validatePrompt(String prompt) {
        if (prompt == null || prompt.isBlank()) {
            throw new IllegalArgumentException("Prompt cannot be empty");
        }
        if (prompt.length() > 10000) {
            throw new IllegalArgumentException("Prompt exceeds maximum length");
        }
        for (Pattern p : ABUSE_PATTERNS) {
            if (p.matcher(prompt).find()) {
                throw new IllegalArgumentException("Prompt contains prohibited content");
            }
        }
    }

    /**
     * Delegates to the provider-agnostic {@link AiGateway} (timeouts, retries, usage/cost logging);
     * the prompt validation and per-IP limit of this legacy endpoint are preserved.
     */
    private String callGemini(String prompt, String type, String userId) {
        validatePrompt(prompt);

        String clientIp = resolveClientIp();
        if (!rateLimiter.isAllowed(clientIp)) {
            throw new RuntimeException("Rate limit exceeded. Try again later.");
        }

        AiOperation operation = "generateFeedback".equals(type)
                ? AiOperation.LEGACY_FEEDBACK : AiOperation.LEGACY_QUESTIONS;
        try {
            return aiGateway.generateText(operation, prompt, userId);
        } catch (AiException e) {
            throw new RuntimeException("Error calling AI provider: " + e.getMessage(), e);
        }
    }

    private String resolveClientIp() {
        ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs != null) {
            HttpServletRequest req = attrs.getRequest();
            String xfwd = req.getHeader("X-Forwarded-For");
            if (xfwd != null && !xfwd.isBlank()) {
                return xfwd.split(",")[0].trim();
            }
            return req.getRemoteAddr();
        }
        return "unknown";
    }

}
