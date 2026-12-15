package com.interviewprephub.backend.support;

import com.interviewprephub.backend.ai.provider.AiCompletion;
import com.interviewprephub.backend.ai.provider.AiException;
import com.interviewprephub.backend.ai.provider.AiPrompt;
import com.interviewprephub.backend.ai.provider.AiProvider;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Test double for {@link AiProvider}: answers from the prompt content with deterministic JSON
 * and lets tests queue failures or raw responses. Used only by tests.
 */
public class ScriptedAiProvider implements AiProvider {

    private final Deque<Function<AiPrompt, AiCompletion>> queued = new ArrayDeque<>();
    private final List<AiPrompt> received = new ArrayList<>();
    private final AtomicInteger batch = new AtomicInteger();
    private boolean configured = true;

    @Override
    public String name() {
        return "scripted";
    }

    @Override
    public String model() {
        return "scripted-model";
    }

    @Override
    public boolean isConfigured() {
        return configured;
    }

    public synchronized void setConfigured(boolean configured) {
        this.configured = configured;
    }

    public synchronized void reset() {
        queued.clear();
        received.clear();
        configured = true;
    }

    public synchronized void enqueueFailure(AiException.Kind kind) {
        queued.add(p -> {
            throw new AiException(kind, "scripted " + kind);
        });
    }

    public synchronized void enqueueRaw(String text) {
        queued.add(p -> completion(text));
    }

    public synchronized List<AiPrompt> received() {
        return List.copyOf(received);
    }

    @Override
    public synchronized AiCompletion complete(AiPrompt prompt) {
        received.add(prompt);
        Function<AiPrompt, AiCompletion> next = queued.poll();
        if (next != null) {
            return next.apply(prompt);
        }
        return completion(respond(prompt.userMessage()));
    }

    private static AiCompletion completion(String text) {
        return new AiCompletion(text, "scripted", "scripted-model", 1000, 500, "STOP");
    }

    private String respond(String user) {
        if (user.contains("<<<CANDIDATE_ANSWER")) {
            String answer = user.substring(user.indexOf("<<<CANDIDATE_ANSWER"), user.indexOf("CANDIDATE_ANSWER>>>"));
            int score = answer.contains("excellent") ? 90 : answer.contains("weak") ? 30 : 65;
            String coding = user.contains("This is a CODING question")
                    ? "{\"isCorrect\":true,\"edgeCasesHandled\":[\"empty input\"],\"edgeCasesMissed\":[\"overflow\"],"
                    + "\"timeComplexity\":\"O(n)\",\"spaceComplexity\":\"O(1)\",\"optimalTimeComplexity\":\"O(n)\","
                    + "\"codeQualityNotes\":[]}" : "null";
            return "{\"overallScore\":" + score + ",\"scores\":{\"correctness\":7,\"completeness\":6,"
                    + "\"technicalDepth\":6,\"clarity\":8,\"relevance\":9},\"strengths\":[\"Clear\"],"
                    + "\"weaknesses\":[\"Shallow\"],\"missingConcepts\":[\"Happens-before\",\"Volatile\"],"
                    + "\"suggestedImprovements\":[\"Add an example\"],\"idealAnswer\":\"Ideal\",\"summary\":\"OK\","
                    + "\"codingAnalysis\":" + coding + "}";
        }
        if (user.contains("<<<HISTORY")) {
            String n = group(user, "Question (\\d+) of");
            String d = group(user, "Required difficulty for this question: (\\w+)");
            return "{\"question\":\"Mock question " + n + " at " + d + "\",\"type\":\"SCENARIO\",\"topic\":\"Topic " + n + "\"}";
        }
        if (user.contains("<<<RESULTS")) {
            return "{\"summary\":\"Solid\",\"strengths\":[\"a\"],\"weaknesses\":[\"b\"],\"improvementAreas\":[\"c\"],"
                    + "\"topicBreakdown\":[{\"topic\":\"Topic 1\",\"score\":70,\"comment\":\"ok\"}],\"recommendation\":\"HIRE\"}";
        }
        if (user.contains("<<<PERFORMANCE")) {
            int weeks = Integer.parseInt(group(user, "Plan length: (\\d+)"));
            StringBuilder w = new StringBuilder();
            for (int i = 1; i <= weeks + 1; i++) { // one extra week: the service must trim it
                w.append(i > 1 ? "," : "").append("{\"week\":").append(i).append(",\"theme\":\"Theme ").append(i)
                        .append("\",\"goals\":[\"g\"],\"topics\":[\"t\"],\"practiceTasks\":[\"p\"],\"milestone\":\"m\"}");
            }
            return "{\"summary\":\"Plan\",\"focusAreas\":[{\"topic\":\"Concurrency\",\"reason\":\"low\",\"priority\":\"HIGH\"}],"
                    + "\"weeks\":[" + w + "],\"dailyHabits\":[\"Practice daily\"]}";
        }
        if (user.contains("<<<RESUME")) {
            return "{\"summary\":\"Backend engineer\",\"totalExperienceYears\":3,\"currentRole\":\"Backend Engineer\","
                    + "\"skills\":[{\"name\":\"Java\",\"category\":\"Language\"}],\"technologies\":[\"Java\",\"Kafka\",\"Java\"],"
                    + "\"experience\":[{\"company\":\"Acme\",\"role\":\"Dev\",\"duration\":\"3y\",\"highlights\":[\"Payments\"]}],"
                    + "\"projects\":[{\"name\":\"Fraud pipeline\",\"description\":\"Streams\",\"technologies\":[\"Kafka\"],"
                    + "\"role\":\"Owner\",\"highlights\":[\"1M events/day\"]}],\"education\":[\"B.Tech\"]}";
        }
        if (user.contains("\"questions\"")) {
            int count = Integer.parseInt(group(user, "Generate exactly (\\d+)"));
            int b = batch.incrementAndGet();
            StringBuilder q = new StringBuilder();
            for (int i = 0; i <= count; i++) { // one in-batch duplicate (i == count repeats i == 0)
                int idx = i == count ? 0 : i;
                q.append(i > 0 ? "," : "").append("{\"question\":\"Scripted question ").append(idx).append(" batch ")
                        .append(b).append("?\",\"type\":\"coding\",\"difficulty\":\"MEDIUM\",\"topic\":\"Core\","
                                + "\"answer\":\"Answer\",\"explanation\":\"Why\",\"example\":\"\",\"basedOn\":\"Fraud pipeline\","
                                + "\"followUpQuestions\":[\"F1\"],\"keyPoints\":[\"K1\",\"K2\"]}");
            }
            return "```json\n{\"questions\":[" + q + "]}\n```";
        }
        return "{}";
    }

    private static String group(String text, String regex) {
        Matcher m = Pattern.compile(regex).matcher(text);
        return m.find() ? m.group(1) : "1";
    }
}
