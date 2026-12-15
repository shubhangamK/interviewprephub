package com.interviewprephub.backend.ai.core;

import java.util.Map;

/**
 * A structured AI request.
 *
 * @param operation  logical operation (logging, cache namespace)
 * @param template   prompt template name under {@code classpath:prompts/}
 * @param variables  template variables (untrusted values must already be sanitised)
 * @param type       DTO the JSON response is bound to and bean-validated against
 * @param userKey    stable user identifier used for rate limiting and usage tracking
 * @param cacheKey   optional deterministic key; when set, identical requests are served from cache
 * @param temperature sampling temperature
 */
public record AiCall<T>(
        AiOperation operation,
        String template,
        Map<String, String> variables,
        Class<T> type,
        String userKey,
        String cacheKey,
        double temperature) {
}
