package com.interviewprephub.backend.serviceImpl.ai;

import com.interviewprephub.backend.dto.ai.UsageDto;
import com.interviewprephub.backend.entity.User;
import com.interviewprephub.backend.repository.AiRequestLogRepository;
import com.interviewprephub.backend.service.ai.AiUsageService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class AiUsageServiceImpl implements AiUsageService {

    private final AiRequestLogRepository logs;

    public AiUsageServiceImpl(AiRequestLogRepository logs) {
        this.logs = logs;
    }

    @Override
    public UsageDto usage(User user, int days) {
        List<UsageDto.OperationUsage> ops = logs.aggregateUsage(user.getEmail(), LocalDateTime.now().minusDays(days))
                .stream()
                .map(row -> new UsageDto.OperationUsage(
                        String.valueOf(row[0]), num(row[1]), num(row[2]), num(row[3]), num(row[4]), num(row[5]),
                        decimal(row[6]), row[7] == null ? null : Math.round(((Number) row[7]).doubleValue())))
                .toList();
        return new UsageDto(days,
                ops.stream().mapToLong(UsageDto.OperationUsage::requests).sum(),
                ops.stream().mapToLong(UsageDto.OperationUsage::failures).sum(),
                ops.stream().mapToLong(UsageDto.OperationUsage::cacheHits).sum(),
                ops.stream().mapToLong(UsageDto.OperationUsage::inputTokens).sum(),
                ops.stream().mapToLong(UsageDto.OperationUsage::outputTokens).sum(),
                ops.stream().map(UsageDto.OperationUsage::estimatedCostUsd).reduce(BigDecimal.ZERO, BigDecimal::add),
                ops);
    }

    private static long num(Object value) {
        return value == null ? 0 : ((Number) value).longValue();
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal d = value instanceof BigDecimal b ? b : new BigDecimal(value.toString());
        return d.setScale(6, RoundingMode.HALF_UP);
    }
}
