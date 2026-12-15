package com.interviewprephub.backend.ai.provider;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Shared HTTP plumbing for providers: performs the POST without throwing on 4xx/5xx and maps
 * transport/status failures onto {@link AiException} kinds. Never includes URLs or headers
 * (which may carry credentials) in exception messages.
 */
final class HttpAiSupport {

    record RawResponse(int status, HttpHeaders headers, String body) {
    }

    private HttpAiSupport() {
    }

    static RawResponse post(RestClient client, String uri, Consumer<HttpHeaders> headers, String jsonBody) {
        try {
            return client.post()
                    .uri(uri)
                    .headers(headers)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(jsonBody)
                    .exchange((request, response) -> {
                        byte[] bytes = response.getBody().readAllBytes();
                        return new RawResponse(response.getStatusCode().value(), response.getHeaders(),
                                new String(bytes, StandardCharsets.UTF_8));
                    });
        } catch (ResourceAccessException e) {
            throw new AiException(AiException.Kind.UNAVAILABLE,
                    "AI provider did not respond in time or could not be reached", null, e);
        } catch (RestClientException e) {
            throw new AiException(AiException.Kind.UNAVAILABLE, "AI provider request failed", null, e);
        }
    }

    static AiException mapErrorStatus(String providerName, RawResponse response, String providerMessage) {
        int status = response.status();
        String detail = providerMessage == null || providerMessage.isBlank()
                ? "" : ": " + truncate(providerMessage, 200);
        if (status == 429) {
            return new AiException(AiException.Kind.RATE_LIMITED,
                    "AI provider rate limit reached. Please retry shortly", retryAfter(response.headers()));
        }
        if (status == 401 || status == 403) {
            return new AiException(AiException.Kind.AUTHENTICATION,
                    providerName + " rejected the configured credentials");
        }
        if (status == 400 && providerMessage != null
                && (providerMessage.contains("API key") || providerMessage.contains("API_KEY"))) {
            return new AiException(AiException.Kind.AUTHENTICATION,
                    providerName + " rejected the configured API key");
        }
        if (status >= 500) {
            return new AiException(AiException.Kind.UNAVAILABLE,
                    providerName + " is temporarily unavailable (HTTP " + status + ")", retryAfter(response.headers()));
        }
        return new AiException(AiException.Kind.INVALID_REQUEST,
                providerName + " rejected the request (HTTP " + status + ")" + detail);
    }

    static Duration retryAfter(HttpHeaders headers) {
        if (headers == null) {
            return null;
        }
        String value = headers.getFirst(HttpHeaders.RETRY_AFTER);
        if (value == null) {
            return null;
        }
        try {
            return Duration.ofSeconds(Long.parseLong(value.trim()));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max) + "…";
    }

    static Map<String, Object> textPart(String text) {
        return Map.of("text", text);
    }
}
