package com.interviewprephub.backend.config.ai;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/**
 * Externalised AI configuration (prefix {@code ai}). Secrets are only ever bound from
 * environment variables / .env; nothing here has a hard-coded key.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "ai")
public class AiProperties {

    /** Active provider name: {@code gemini} or {@code openai}. */
    private String provider = "gemini";
    private Duration connectTimeout = Duration.ofSeconds(5);
    private Duration readTimeout = Duration.ofSeconds(60);
    /** Retries after the first attempt for retryable failures (429, 5xx, timeouts). */
    private int maxRetries = 2;
    private Duration retryBackoff = Duration.ofMillis(800);
    /** Upper bound for a single back-off wait, including provider Retry-After hints. */
    private Duration maxRetryWait = Duration.ofSeconds(8);
    private int maxOutputTokens = 8192;
    private RateLimit rateLimit = new RateLimit();
    private Cache cache = new Cache();
    private Provider gemini = new Provider();
    private Provider openai = new Provider();
    /** Per-model pricing keyed by model id, e.g. {@code ai.pricing[gemini-2.5-flash].input-per-million}. */
    private Map<String, Price> pricing = new HashMap<>();
    private Resume resume = new Resume();

    @Getter
    @Setter
    public static class RateLimit {
        private int requestsPerMinute = 20;
    }

    @Getter
    @Setter
    public static class Cache {
        private Duration ttl = Duration.ofDays(7);
    }

    @Getter
    @Setter
    public static class Provider {
        private String apiKey;
        private String baseUrl;
        private String model;
        /** Gemini only: -1 keeps the model default, 0 disables thinking. */
        private int thinkingBudget = -1;
    }

    @Getter
    @Setter
    public static class Price {
        private BigDecimal inputPerMillion = BigDecimal.ZERO;
        private BigDecimal outputPerMillion = BigDecimal.ZERO;
    }

    @Getter
    @Setter
    public static class Resume {
        private long maxSizeBytes = 5L * 1024 * 1024;
        private int maxPerUser = 5;
    }
}
