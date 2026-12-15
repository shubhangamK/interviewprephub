package com.interviewprephub.backend.ai.core;

public record AiResult<T>(T value, String provider, String model, boolean cached) {
}
