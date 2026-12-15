package com.interviewprephub.backend.dto.ai;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.interviewprephub.backend.dto.ai.payload.ResumeProfilePayload;

import java.time.LocalDateTime;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ResumeDto(Long id, String fileName, Long sizeBytes, ResumeProfilePayload profile,
                        LocalDateTime createdAt) {
}
