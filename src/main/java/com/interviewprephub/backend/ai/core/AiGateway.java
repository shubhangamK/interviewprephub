package com.interviewprephub.backend.ai.core;

import com.interviewprephub.backend.ai.prompt.PromptTemplateService;
import com.interviewprephub.backend.ai.provider.AiCompletion;
import com.interviewprephub.backend.ai.provider.AiException;
import com.interviewprephub.backend.ai.provider.AiPrompt;
import com.interviewprephub.backend.ai.provider.AiProvider;
import com.interviewprephub.backend.ai.provider.AiProviderRegistry;
import com.interviewprephub.backend.config.RateLimiter;
import com.interviewprephub.backend.config.ai.AiProperties;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.Comparator;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * The single entry point for AI calls. Responsibilities:
 * <ul>
 *   <li>provider selection (via {@link AiProviderRegistry}) — business code is provider-agnostic</li>
 *   <li>per-user rate limiting to protect quota</li>
 *   <li>response caching for deterministic, reusable operations</li>
 *   <li>retries with exponential back-off + jitter, honouring provider Retry-After</li>
 *   <li>robust JSON extraction, binding and Bean Validation of structured output</li>
 *   <li>usage logging (tokens, estimated cost, latency, provider/model) for every attempt</li>
 * </ul>
 */
@Component
public class AiGateway {

    private static final Logger log = LoggerFactory.getLogger(AiGateway.class);

    private final AiProviderRegistry registry;
    private final PromptTemplateService templates;
    private final AiUsageRecorder usage;
    private final AiResponseCacheService cache;
    private final Validator validator;
    private final AiProperties properties;
    private final JsonMapper mapper;
    private final RateLimiter userRateLimiter;

    public AiGateway(AiProviderRegistry registry,
                     PromptTemplateService templates,
                     AiUsageRecorder usage,
                     AiResponseCacheService cache,
                     Validator validator,
                     AiProperties properties,
                     JsonMapper jsonMapper) {
        this.registry = registry;
        this.templates = templates;
        this.usage = usage;
        this.cache = cache;
        this.validator = validator;
        this.properties = properties;
        this.mapper = jsonMapper.rebuild()
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_ENUMS)
                .build();
        this.userRateLimiter = new RateLimiter(Math.max(1, properties.getRateLimit().getRequestsPerMinute()),
                1, TimeUnit.MINUTES);
    }

    /** Status information for the UI (never exposes keys). */
    public ProviderStatus status() {
        AiProvider provider = registry.active();
        return new ProviderStatus(provider.name(), provider.model(), provider.isConfigured());
    }

    public record ProviderStatus(String provider, String model, boolean configured) {
    }

    /** Executes a structured call and returns a validated DTO. */
    public <T> AiResult<T> generate(AiCall<T> call) {
        AiProvider provider = registry.active();
        if (!provider.isConfigured()) {
            throw new AiException(AiException.Kind.NOT_CONFIGURED,
                    "AI features are not configured on the server. Please contact the administrator.");
        }

        String fullCacheKey = call.cacheKey() == null ? null
                : AiResponseCacheService.sha256(call.operation().name(), provider.name(), provider.model(),
                call.template(), call.cacheKey());
        if (fullCacheKey != null) {
            var hit = cache.get(fullCacheKey);
            if (hit.isPresent()) {
                try {
                    T value = parseAndValidate(hit.get(), call.type());
                    usage.cacheHit(call.operation(), call.userKey(), provider.name(), provider.model());
                    return new AiResult<>(value, provider.name(), provider.model(), true);
                } catch (AiException e) {
                    log.warn("Discarding invalid cached AI response for {}", call.operation());
                }
            }
        }

        if (!userRateLimiter.isAllowed(call.userKey() == null ? "anonymous" : call.userKey())) {
            throw new AiException(AiException.Kind.USER_RATE_LIMITED,
                    "You have reached the AI request limit. Please wait a minute and try again.",
                    Duration.ofSeconds(60));
        }

        PromptTemplateService.RenderedPrompt rendered = templates.render(call.template(), call.variables());
        AiPrompt prompt = new AiPrompt(rendered.system(), rendered.user(), true, call.temperature(),
                properties.getMaxOutputTokens());
        String loggedPrompt = "[template:" + call.template() + "]\n" + rendered.user();

        int maxAttempts = Math.max(0, properties.getMaxRetries()) + 1;
        boolean invalidResponseRetried = false;
        AiException last = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            long start = System.nanoTime();
            AiCompletion completion = null;
            try {
                completion = provider.complete(prompt);
                String json = extractJson(completion.text());
                T value = parseAndValidate(json, call.type());
                usage.success(call.operation(), call.userKey(), loggedPrompt, completion, elapsedMs(start));
                if (fullCacheKey != null) {
                    cache.put(fullCacheKey, call.operation(), json);
                }
                return new AiResult<>(value, completion.provider(), completion.model(), false);
            } catch (AiException e) {
                last = e;
                usage.failure(call.operation(), call.userKey(), loggedPrompt, provider.name(), provider.model(),
                        completion, e.getKind() + ": " + e.getMessage(), elapsedMs(start));
                log.warn("AI {} attempt {}/{} failed: {} ({})", call.operation(), attempt, maxAttempts,
                        e.getKind(), e.getMessage());
                if (!e.isRetryable() || attempt == maxAttempts) {
                    break;
                }
                if (e.getKind() == AiException.Kind.INVALID_RESPONSE) {
                    if (invalidResponseRetried) {
                        break;
                    }
                    invalidResponseRetried = true;
                    continue; // re-ask immediately; malformed output is usually transient
                }
                sleep(backoff(attempt, e.getRetryAfter()));
            }
        }
        throw last;
    }

    /**
     * Free-text call used by the pre-existing question/feedback endpoints, so they share the same
     * provider abstraction, timeouts, retries and usage logging.
     */
    public String generateText(AiOperation operation, String userPrompt, String userKey) {
        AiProvider provider = registry.active();
        if (!provider.isConfigured()) {
            throw new AiException(AiException.Kind.NOT_CONFIGURED,
                    "AI features are not configured on the server. Please contact the administrator.");
        }
        AiPrompt prompt = new AiPrompt(null, userPrompt, false, 0.7, properties.getMaxOutputTokens());
        int maxAttempts = Math.max(0, properties.getMaxRetries()) + 1;
        AiException last = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            long start = System.nanoTime();
            try {
                AiCompletion completion = provider.complete(prompt);
                usage.success(operation, userKey, userPrompt, completion, elapsedMs(start));
                return completion.text();
            } catch (AiException e) {
                last = e;
                usage.failure(operation, userKey, userPrompt, provider.name(), provider.model(), null,
                        e.getKind() + ": " + e.getMessage(), elapsedMs(start));
                if (!e.isRetryable() || e.getKind() == AiException.Kind.INVALID_RESPONSE || attempt == maxAttempts) {
                    break;
                }
                sleep(backoff(attempt, e.getRetryAfter()));
            }
        }
        throw last;
    }

    <T> T parseAndValidate(String json, Class<T> type) {
        T value;
        try {
            value = mapper.readValue(json, type);
        } catch (JacksonException e) {
            throw new AiException(AiException.Kind.INVALID_RESPONSE,
                    "The AI returned malformed structured output", null, e);
        }
        if (value == null) {
            throw new AiException(AiException.Kind.INVALID_RESPONSE, "The AI returned an empty result");
        }
        Set<ConstraintViolation<T>> violations = validator.validate(value);
        if (!violations.isEmpty()) {
            String details = violations.stream()
                    .sorted(Comparator.comparing(v -> v.getPropertyPath().toString()))
                    .limit(5)
                    .map(v -> v.getPropertyPath() + " " + v.getMessage())
                    .collect(Collectors.joining("; "));
            throw new AiException(AiException.Kind.INVALID_RESPONSE,
                    "The AI response did not match the expected structure (" + details + ")");
        }
        return value;
    }

    /** Strips markdown fences / prose around the outermost JSON object. */
    static String extractJson(String text) {
        if (text == null) {
            throw new AiException(AiException.Kind.INVALID_RESPONSE, "The AI returned an empty response");
        }
        String s = text.trim();
        if (s.startsWith("```")) {
            s = s.replaceFirst("^```[a-zA-Z]*\\s*", "").replaceFirst("\\s*```\\s*$", "");
        }
        int start = s.indexOf('{');
        int end = s.lastIndexOf('}');
        if (start < 0 || end <= start) {
            throw new AiException(AiException.Kind.INVALID_RESPONSE, "The AI response did not contain JSON");
        }
        return s.substring(start, end + 1);
    }

    private Duration backoff(int attempt, Duration retryAfter) {
        Duration max = properties.getMaxRetryWait();
        if (retryAfter != null && !retryAfter.isNegative()) {
            return retryAfter.compareTo(max) > 0 ? max : retryAfter;
        }
        long base = properties.getRetryBackoff().toMillis() * (1L << (attempt - 1));
        long jitter = ThreadLocalRandom.current().nextLong(0, Math.max(1, base / 2));
        return Duration.ofMillis(Math.min(max.toMillis(), base + jitter));
    }

    private static void sleep(Duration duration) {
        try {
            Thread.sleep(duration.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AiException(AiException.Kind.UNAVAILABLE, "AI request interrupted");
        }
    }

    private static long elapsedMs(long startNanos) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
    }
}
