package com.interviewprephub.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** Persistent cache of validated AI JSON responses, keyed by a SHA-256 of operation + model + inputs. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "ai_response_cache", indexes = {
        @Index(name = "idx_ai_response_cache_expires", columnList = "expires_at")
})
public class AiResponseCache {

    @Id
    @Column(name = "cache_key", length = 64)
    private String cacheKey;

    @Column(name = "operation", nullable = false, length = 40)
    private String operation;

    @Column(name = "response", nullable = false, columnDefinition = "TEXT")
    private String response;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;
}
