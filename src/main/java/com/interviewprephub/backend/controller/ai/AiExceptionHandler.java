package com.interviewprephub.backend.controller.ai;

import com.interviewprephub.backend.ai.provider.AiException;
import com.interviewprephub.backend.dto.ai.ApiError;
import com.interviewprephub.backend.exception.ConflictException;
import com.interviewprephub.backend.exception.InvalidFileException;
import com.interviewprephub.backend.exception.ResourceNotFoundException;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Error mapping for the AI API only (scoped to this package so existing endpoints keep their
 * current behaviour). Internal details (provider errors, prompts, stack traces) are logged, never returned.
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackages = "com.interviewprephub.backend.controller.ai")
public class AiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(AiExceptionHandler.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> invalidBody(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError fe : ex.getBindingResult().getFieldErrors()) {
            errors.putIfAbsent(fe.getField(), fe.getDefaultMessage());
        }
        return ResponseEntity.badRequest().body(ApiError.of("VALIDATION_ERROR", "Request validation failed", errors));
    }

    @ExceptionHandler({HandlerMethodValidationException.class, ConstraintViolationException.class,
            MethodArgumentTypeMismatchException.class, MissingServletRequestParameterException.class,
            MissingServletRequestPartException.class})
    public ResponseEntity<ApiError> invalidParameters(Exception ex) {
        return ResponseEntity.badRequest().body(ApiError.of("VALIDATION_ERROR", "Invalid or missing request parameters"));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> unreadable(HttpMessageNotReadableException ex) {
        return ResponseEntity.badRequest().body(ApiError.of("MALFORMED_REQUEST",
                "Malformed JSON body or invalid value for an enumerated field"));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiError> badRequest(IllegalArgumentException ex) {
        return ResponseEntity.badRequest().body(ApiError.of("BAD_REQUEST", ex.getMessage()));
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiError> notFound(ResourceNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiError.of("NOT_FOUND", ex.getMessage()));
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ApiError> conflict(ConflictException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiError.of("CONFLICT", ex.getMessage()));
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<ApiError> concurrentUpdate(ObjectOptimisticLockingFailureException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiError.of("CONFLICT",
                "This resource was updated by another request. Refresh and try again."));
    }

    @ExceptionHandler(InvalidFileException.class)
    public ResponseEntity<ApiError> invalidFile(InvalidFileException ex) {
        HttpStatus status = ex.isUnsupportedType() ? HttpStatus.UNSUPPORTED_MEDIA_TYPE : HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status).body(ApiError.of("INVALID_FILE", ex.getMessage()));
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiError> unauthenticated(AuthenticationException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(ApiError.of("UNAUTHORIZED", "Authentication required"));
    }

    @ExceptionHandler(AiException.class)
    public ResponseEntity<ApiError> ai(AiException ex) {
        log.warn("AI request failed: kind={} message={}", ex.getKind(), ex.getMessage());
        return switch (ex.getKind()) {
            case NOT_CONFIGURED -> ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(ApiError.of("AI_NOT_CONFIGURED", ex.getMessage()));
            // These are server configuration problems (bad/expired API key, retired model name), not outages,
            // so say so instead of suggesting a retry. Details stay in the server log.
            case AUTHENTICATION -> ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body(ApiError.of("AI_PROVIDER_ERROR",
                            "The AI service rejected the server's API key. The site admin needs to check the AI key setting."));
            case INVALID_REQUEST -> ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body(ApiError.of("AI_PROVIDER_ERROR",
                            "The AI service rejected the request, likely a server setting such as the AI model name. "
                                    + "The site admin can find the details in the server log."));
            case RATE_LIMITED, USER_RATE_LIMITED -> {
                long seconds = ex.getRetryAfter() == null ? 30 : Math.max(1, ex.getRetryAfter().toSeconds());
                yield ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                        .header(HttpHeaders.RETRY_AFTER, String.valueOf(seconds))
                        .body(ApiError.retryable(ex.getKind() == AiException.Kind.USER_RATE_LIMITED
                                ? "RATE_LIMITED" : "AI_RATE_LIMITED", ex.getMessage(), seconds));
            }
            case UNAVAILABLE -> ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(ApiError.of("AI_UNAVAILABLE", "The AI service is temporarily unavailable. Please try again shortly."));
            case CONTENT_BLOCKED -> ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT)
                    .body(ApiError.of("AI_CONTENT_BLOCKED", ex.getMessage()));
            case INVALID_RESPONSE -> ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body(ApiError.of("AI_INVALID_RESPONSE",
                            "The AI returned an unusable response. Please try again."));
        };
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> unexpected(Exception ex) {
        log.error("Unexpected error in AI API", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiError.of("INTERNAL_ERROR", "An unexpected error occurred"));
    }
}
