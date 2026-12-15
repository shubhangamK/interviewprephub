package com.interviewprephub.backend.dto.ai;

/** Allow-lists for short free-text fields that are interpolated into prompts. */
public final class ValidationPatterns {

    /** Letters, digits, spaces and common tech punctuation: "C++", "Node.js", "CI/CD", "C#", "Spring Boot (3.x)". */
    public static final String LABEL = "^[\\p{L}\\p{N} +#./()&,_'-]{1,80}$";
    public static final String LABEL_MESSAGE = "may only contain letters, numbers, spaces and + # . / ( ) & , _ ' -";

    private ValidationPatterns() {
    }
}
