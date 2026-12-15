package com.interviewprephub.backend.ai.provider;

/**
 * Abstraction over an LLM vendor. Business services never talk to a provider directly;
 * they go through {@link com.interviewprephub.backend.ai.core.AiGateway}, so switching
 * vendors is a configuration change ({@code ai.provider}).
 */
public interface AiProvider {

    /** Stable identifier used in configuration and usage logs, e.g. {@code gemini}. */
    String name();

    /** Model identifier used for requests and pricing lookups. */
    String model();

    /** Whether credentials are present. Unconfigured providers fail fast with NOT_CONFIGURED. */
    boolean isConfigured();

    /**
     * Executes a single completion. Implementations must translate every failure into an
     * {@link AiException} with an appropriate {@link AiException.Kind}.
     */
    AiCompletion complete(AiPrompt prompt);
}
