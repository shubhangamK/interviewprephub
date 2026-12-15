package com.interviewprephub.backend.dto.ai;

import com.interviewprephub.backend.dto.ai.payload.RoadmapPayload;

import java.time.LocalDateTime;

public record RoadmapDto(Long id, String targetRole, int weeks, Integer hoursPerWeek,
                         RoadmapPayload roadmap, LocalDateTime createdAt) {
}
