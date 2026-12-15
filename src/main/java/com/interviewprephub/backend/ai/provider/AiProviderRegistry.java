package com.interviewprephub.backend.ai.provider;

import com.interviewprephub.backend.config.ai.AiProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Resolves the active {@link AiProvider} from {@code ai.provider}; fails fast on unknown names. */
@Component
public class AiProviderRegistry {

    private static final Logger log = LoggerFactory.getLogger(AiProviderRegistry.class);

    private final AiProvider active;

    public AiProviderRegistry(List<AiProvider> providers, AiProperties properties) {
        Map<String, AiProvider> byName = providers.stream()
                .collect(Collectors.toMap(p -> p.name().toLowerCase(Locale.ROOT), Function.identity()));
        String requested = properties.getProvider() == null
                ? "gemini" : properties.getProvider().trim().toLowerCase(Locale.ROOT);
        this.active = byName.get(requested);
        if (active == null) {
            throw new IllegalStateException("Unknown ai.provider '" + requested + "'. Supported: " + byName.keySet());
        }
        if (active.isConfigured()) {
            log.info("AI provider '{}' active with model '{}'", active.name(), active.model());
        } else {
            log.warn("AI provider '{}' has no API key configured; AI features will return 503 until it is set",
                    active.name());
        }
    }

    public AiProvider active() {
        return active;
    }
}
