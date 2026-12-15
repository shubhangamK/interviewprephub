package com.interviewprephub.backend.repository;

import com.interviewprephub.backend.entity.AiRequestLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface AiRequestLogRepository
        extends JpaRepository<AiRequestLog, Long> {

    List<AiRequestLog> findByUserIdOrderByCreatedAtDesc(String userId);

    List<AiRequestLog> findByTypeOrderByCreatedAtDesc(String type);

    /**
     * Per-operation usage aggregate for a user:
     * [type, requests, failures, cachedHits, inputTokens, outputTokens, cost, avgLatencyMs].
     */
    @Query("""
            select l.type, count(l),
                   sum(case when l.status <> 'SUCCESS' then 1 else 0 end),
                   sum(case when l.cached = true then 1 else 0 end),
                   coalesce(sum(l.inputTokens), 0), coalesce(sum(l.outputTokens), 0),
                   coalesce(sum(l.estimatedCostUsd), 0), avg(l.latencyMs)
            from AiRequestLog l
            where l.userId = :userId and l.createdAt >= :since
            group by l.type
            order by l.type
            """)
    List<Object[]> aggregateUsage(@Param("userId") String userId, @Param("since") LocalDateTime since);
}
