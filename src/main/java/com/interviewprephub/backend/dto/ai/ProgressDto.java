package com.interviewprephub.backend.dto.ai;

import java.time.LocalDate;
import java.util.List;

public record ProgressDto(int days, List<DailyPoint> daily, List<MockPoint> mockInterviews) {

    public record DailyPoint(LocalDate date, int answers, double averageScore) {
    }

    public record MockPoint(Long sessionId, LocalDate date, String technology, Double score) {
    }
}
