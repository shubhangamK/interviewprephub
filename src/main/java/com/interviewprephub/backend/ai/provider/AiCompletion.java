package com.interviewprephub.backend.ai.provider;

/** Provider-neutral response including token accounting used for cost tracking. */
public record AiCompletion(
        String text,
        String provider,
        String model,
        int inputTokens,
        int outputTokens,
        String finishReason) {

    public int totalTokens() {
        return inputTokens + outputTokens;
    }
}
