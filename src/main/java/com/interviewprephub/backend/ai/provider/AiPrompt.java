package com.interviewprephub.backend.ai.provider;

/** Provider-neutral request: a system instruction, one user message and generation settings. */
public record AiPrompt(
        String systemInstruction,
        String userMessage,
        boolean jsonResponse,
        double temperature,
        int maxOutputTokens) {
}
