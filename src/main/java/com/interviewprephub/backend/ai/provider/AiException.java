package com.interviewprephub.backend.ai.provider;

import java.time.Duration;

/**
 * Single, provider-neutral failure type for everything AI related. The {@link Kind}
 * drives retry decisions in the gateway and HTTP status mapping in the API layer.
 * Messages are safe to show to end users: they never contain keys, prompts or URLs.
 */
public class AiException extends RuntimeException {

    public enum Kind {
        NOT_CONFIGURED(false),
        AUTHENTICATION(false),
        RATE_LIMITED(true),
        USER_RATE_LIMITED(false),
        UNAVAILABLE(true),
        INVALID_REQUEST(false),
        CONTENT_BLOCKED(false),
        INVALID_RESPONSE(true);

        private final boolean retryable;

        Kind(boolean retryable) {
            this.retryable = retryable;
        }

        public boolean isRetryable() {
            return retryable;
        }
    }

    private final Kind kind;
    private final Duration retryAfter;

    public AiException(Kind kind, String message) {
        this(kind, message, null, null);
    }

    public AiException(Kind kind, String message, Duration retryAfter) {
        this(kind, message, retryAfter, null);
    }

    public AiException(Kind kind, String message, Duration retryAfter, Throwable cause) {
        super(message, cause);
        this.kind = kind;
        this.retryAfter = retryAfter;
    }

    public Kind getKind() {
        return kind;
    }

    public Duration getRetryAfter() {
        return retryAfter;
    }

    public boolean isRetryable() {
        return kind.isRetryable();
    }
}
