package com.interviewprephub.backend.serviceImpl.ai;

import com.interviewprephub.backend.entity.enums.Difficulty;
import com.interviewprephub.backend.entity.enums.QuestionType;

import java.util.Locale;

/** Lenient parsing of enum values returned by the model. */
final class AiEnums {

    private AiEnums() {
    }

    static QuestionType questionType(String value, QuestionType fallback) {
        if (value == null) {
            return fallback;
        }
        String v = value.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        if (v.contains("SYSTEM")) {
            return QuestionType.SYSTEM_DESIGN;
        }
        if (v.contains("CODING") || v.contains("CODE") || v.contains("PROGRAM")) {
            return QuestionType.CODING;
        }
        if (v.contains("SCENARIO") || v.contains("PRACTICAL") || v.contains("SITUATION")) {
            return QuestionType.SCENARIO;
        }
        if (v.contains("BEHAVIOR")) {
            return QuestionType.BEHAVIORAL;
        }
        if (v.contains("THEOR") || v.contains("CONCEPT")) {
            return QuestionType.THEORETICAL;
        }
        return fallback;
    }

    static Difficulty difficulty(String value, Difficulty fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return Difficulty.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }
}
