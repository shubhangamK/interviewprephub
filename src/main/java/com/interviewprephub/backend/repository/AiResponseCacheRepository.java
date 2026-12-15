package com.interviewprephub.backend.repository;

import com.interviewprephub.backend.entity.AiResponseCache;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Repository
public interface AiResponseCacheRepository extends JpaRepository<AiResponseCache, String> {

    @Modifying
    @Transactional
    @Query("delete from AiResponseCache c where c.expiresAt < :now")
    int deleteExpired(@Param("now") LocalDateTime now);
}
