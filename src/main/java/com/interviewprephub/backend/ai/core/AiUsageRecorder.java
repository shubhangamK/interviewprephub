package com.interviewprephub.backend.ai.core;

import com.interviewprephub.backend.ai.provider.AiCompletion;
import com.interviewprephub.backend.config.ai.AiProperties;
import com.interviewprephub.backend.entity.AiRequestLog;
import com.interviewprephub.backend.repository.AiRequestLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Persists one {@link AiRequestLog} row per provider attempt with provider, model, tokens,
 * estimated cost and latency. Failures to log never break the user-facing flow.
 */
@Component
public class AiUsageRecorder {

    private static final Logger log = LoggerFactory.getLogger(AiUsageRecorder.class);
    private static final int MAX_STORED_CHARS = 20_000;
    private static final BigDecimal MILLION = BigDecimal.valueOf(1_000_000);

    private final AiRequestLogRepository repository;
    private final AiProperties properties;

    public AiUsageRecorder(AiRequestLogRepository repository, AiProperties properties) {
        this.repository = repository;
        this.properties = properties;
    }

    public void success(AiOperation op, String userKey, String prompt, AiCompletion completion, long latencyMs) {
        save(op, userKey, prompt, completion.text(), "SUCCESS", null, completion.provider(), completion.model(),
                completion.inputTokens(), completion.outputTokens(), latencyMs, false);
    }

    public void failure(AiOperation op, String userKey, String prompt, String provider, String model,
                        AiCompletion completion, String error, long latencyMs) {
        save(op, userKey, prompt, completion == null ? null : completion.text(), "FAILURE", error, provider,
                completion == null ? model : completion.model(),
                completion == null ? null : completion.inputTokens(),
                completion == null ? null : completion.outputTokens(), latencyMs, false);
    }

    public void cacheHit(AiOperation op, String userKey, String provider, String model) {
        save(op, userKey, "[cache hit]", null, "SUCCESS", null, provider, model, 0, 0, 0L, true);
    }

    public BigDecimal estimateCost(String model, Integer inputTokens, Integer outputTokens) {
        AiProperties.Price price = findPrice(model);
        if (price == null || inputTokens == null || outputTokens == null) {
            return BigDecimal.ZERO.setScale(6, RoundingMode.HALF_UP);
        }
        return price.getInputPerMillion().multiply(BigDecimal.valueOf(inputTokens))
                .add(price.getOutputPerMillion().multiply(BigDecimal.valueOf(outputTokens)))
                .divide(MILLION, 6, RoundingMode.HALF_UP);
    }

    private AiProperties.Price findPrice(String model) {
        if (model == null) {
            return null;
        }
        AiProperties.Price exact = properties.getPricing().get(model);
        if (exact != null) {
            return exact;
        }
        // Versioned model ids (e.g. "gemini-2.5-flash-001") fall back to the longest matching prefix.
        return properties.getPricing().entrySet().stream()
                .filter(e -> model.startsWith(e.getKey()))
                .max((a, b) -> Integer.compare(a.getKey().length(), b.getKey().length()))
                .map(java.util.Map.Entry::getValue)
                .orElse(null);
    }

    private void save(AiOperation op, String userKey, String prompt, String response, String status, String error,
                      String provider, String model, Integer in, Integer out, Long latencyMs, boolean cached) {
        try {
            AiRequestLog entry = new AiRequestLog();
            entry.setType(op.name());
            entry.setUserId(userKey);
            entry.setPrompt(truncate(prompt == null ? "" : prompt));
            entry.setResponse(truncate(response));
            entry.setStatus(status);
            entry.setErrorMessage(truncate(error));
            entry.setProvider(provider);
            entry.setModel(model);
            entry.setInputTokens(in);
            entry.setOutputTokens(out);
            entry.setTotalTokens(in == null || out == null ? null : in + out);
            entry.setEstimatedCostUsd(estimateCost(model, in, out));
            entry.setLatencyMs(latencyMs);
            entry.setCached(cached);
            repository.save(entry);
        } catch (RuntimeException e) {
            log.warn("Failed to persist AI usage log for operation {}: {}", op, e.getMessage());
        }
    }

    private static String truncate(String value) {
        if (value == null) {
            return null;
        }
        return value.length() <= MAX_STORED_CHARS ? value : value.substring(0, MAX_STORED_CHARS) + "…[truncated]";
    }
}
