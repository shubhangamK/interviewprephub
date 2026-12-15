package com.interviewprephub.backend.dto.ai;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.Map;

/**
 * Error envelope. {@code detail} mirrors {@code message} for compatibility with the existing
 * frontend error handling, which reads {@code error.detail}.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(boolean success, String code, String message, String detail,
                       Map<String, String> fieldErrors, Long retryAfterSeconds, Instant timestamp) {

    public static ApiError of(String code, String message) {
        return new ApiError(false, code, message, message, null, null, Instant.now());
    }

    public static ApiError of(String code, String message, Map<String, String> fieldErrors) {
        return new ApiError(false, code, message, message, fieldErrors, null, Instant.now());
    }

    public static ApiError retryable(String code, String message, Long retryAfterSeconds) {
        return new ApiError(false, code, message, message, null, retryAfterSeconds, Instant.now());
    }
}
