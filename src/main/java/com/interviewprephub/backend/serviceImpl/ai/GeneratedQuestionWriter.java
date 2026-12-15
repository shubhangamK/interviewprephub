package com.interviewprephub.backend.serviceImpl.ai;

import com.interviewprephub.backend.ai.core.AiResponseCacheService;
import com.interviewprephub.backend.dto.ai.payload.GeneratedQuestionsPayload;
import com.interviewprephub.backend.entity.GeneratedQuestion;
import com.interviewprephub.backend.entity.enums.Difficulty;
import com.interviewprephub.backend.entity.enums.ExperienceLevel;
import com.interviewprephub.backend.entity.enums.QuestionSource;
import com.interviewprephub.backend.entity.enums.QuestionType;
import com.interviewprephub.backend.repository.GeneratedQuestionRepository;
import com.interviewprephub.backend.util.AiJson;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Normalises, de-duplicates and persists AI-generated questions for a user. */
@Component
public class GeneratedQuestionWriter {

    public record Defaults(String technology, String topic, Difficulty difficulty, ExperienceLevel level,
                           QuestionType type, QuestionSource source, Long resumeId) {
    }

    public record WriteResult(List<GeneratedQuestion> saved, int duplicatesSkipped) {
    }

    private final GeneratedQuestionRepository repository;
    private final AiJson json;

    public GeneratedQuestionWriter(GeneratedQuestionRepository repository, AiJson json) {
        this.repository = repository;
        this.json = json;
    }

    public WriteResult persist(Long userId, List<GeneratedQuestionsPayload.Item> items, Defaults defaults, int limit) {
        Map<String, GeneratedQuestionsPayload.Item> unique = new LinkedHashMap<>();
        int skipped = 0;
        for (GeneratedQuestionsPayload.Item item : items) {
            String hash = hash(item.question());
            if (unique.putIfAbsent(hash, item) != null) {
                skipped++;
            }
        }
        Set<String> existing = unique.isEmpty() ? Set.of() : new HashSet<>(repository.findExistingHashes(userId, unique.keySet()));

        List<GeneratedQuestion> saved = new ArrayList<>();
        for (Map.Entry<String, GeneratedQuestionsPayload.Item> entry : unique.entrySet()) {
            if (existing.contains(entry.getKey())) {
                skipped++;
                continue;
            }
            if (saved.size() >= limit) {
                break;
            }
            GeneratedQuestionsPayload.Item item = entry.getValue();
            GeneratedQuestion q = new GeneratedQuestion();
            q.setUserId(userId);
            q.setTechnology(truncate(defaults.technology(), 80));
            q.setTopic(truncate(item.topic() != null && !item.topic().isBlank() ? item.topic() : defaults.topic(), 150));
            q.setDifficulty(AiEnums.difficulty(item.difficulty(), defaults.difficulty()));
            q.setExperienceLevel(defaults.level());
            q.setQuestionType(AiEnums.questionType(item.type(), defaults.type()));
            q.setSource(defaults.source());
            q.setResumeId(defaults.resumeId());
            q.setQuestion(item.question().trim());
            q.setAnswer(item.answer());
            q.setExplanation(item.explanation());
            q.setExample(item.example());
            q.setFollowUpQuestions(json.write(AiJson.clean(item.followUpQuestions(), 5, 600)));
            q.setKeyPoints(json.write(AiJson.clean(item.keyPoints(), 8, 400)));
            q.setBasedOn(truncate(item.basedOn(), 300));
            q.setContentHash(entry.getKey());
            try {
                saved.add(repository.save(q));
            } catch (DataIntegrityViolationException e) {
                skipped++; // concurrent duplicate insert
            }
        }
        return new WriteResult(saved, skipped);
    }

    /** Hash of the question with case, punctuation and whitespace normalised away. */
    static String hash(String question) {
        String normalized = question == null ? "" : question.toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
        return AiResponseCacheService.sha256(normalized);
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        String v = value.trim();
        return v.length() <= max ? v : v.substring(0, max);
    }
}
