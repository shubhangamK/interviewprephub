package com.interviewprephub.backend.entity.enums;

public enum Difficulty {
    EASY, MEDIUM, HARD;

    public Difficulty harder() {
        return this == EASY ? MEDIUM : HARD;
    }

    public Difficulty easier() {
        return this == HARD ? MEDIUM : EASY;
    }
}
