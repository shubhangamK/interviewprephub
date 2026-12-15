package com.interviewprephub.backend.dto.ai;

import java.math.BigDecimal;
import java.util.List;

public record UsageDto(int days, long requests, long failures, long cacheHits, long inputTokens, long outputTokens,
                       BigDecimal estimatedCostUsd, List<OperationUsage> operations) {

    public record OperationUsage(String operation, long requests, long failures, long cacheHits, long inputTokens,
                                 long outputTokens, BigDecimal estimatedCostUsd, Long averageLatencyMs) {
    }
}
