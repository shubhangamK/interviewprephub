package com.interviewprephub.backend.ai.core;

import com.interviewprephub.backend.config.ai.AiProperties;
import com.interviewprephub.backend.entity.AiResponseCache;
import com.interviewprephub.backend.repository.AiResponseCacheRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Optional;

/** DB-backed cache for reusable AI output (survives restarts and works across instances). */
@Component
public class AiResponseCacheService {

    private static final Logger log = LoggerFactory.getLogger(AiResponseCacheService.class);

    private final AiResponseCacheRepository repository;
    private final AiProperties properties;

    public AiResponseCacheService(AiResponseCacheRepository repository, AiProperties properties) {
        this.repository = repository;
        this.properties = properties;
    }

    public Optional<String> get(String key) {
        try {
            return repository.findById(key)
                    .filter(entry -> entry.getExpiresAt().isAfter(LocalDateTime.now()))
                    .map(AiResponseCache::getResponse);
        } catch (RuntimeException e) {
            log.warn("AI cache lookup failed: {}", e.getMessage());
            return Optional.empty();
        }
    }

    public void put(String key, AiOperation operation, String json) {
        try {
            AiResponseCache entry = new AiResponseCache();
            entry.setCacheKey(key);
            entry.setOperation(operation.name());
            entry.setResponse(json);
            entry.setCreatedAt(LocalDateTime.now());
            entry.setExpiresAt(LocalDateTime.now().plus(properties.getCache().getTtl()));
            repository.save(entry);
        } catch (RuntimeException e) {
            log.warn("AI cache write failed: {}", e.getMessage());
        }
    }

    @Scheduled(cron = "0 17 3 * * *")
    public void evictExpired() {
        int removed = repository.deleteExpired(LocalDateTime.now());
        if (removed > 0) {
            log.info("Evicted {} expired AI cache entries", removed);
        }
    }

    public static String sha256(String... parts) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String part : parts) {
                digest.update((part == null ? "" : part).getBytes(StandardCharsets.UTF_8));
                digest.update((byte) 0x1F);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
