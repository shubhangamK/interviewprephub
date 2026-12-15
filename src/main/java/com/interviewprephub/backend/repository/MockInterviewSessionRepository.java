package com.interviewprephub.backend.repository;

import com.interviewprephub.backend.entity.MockInterviewSession;
import com.interviewprephub.backend.entity.enums.InterviewStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface MockInterviewSessionRepository extends JpaRepository<MockInterviewSession, Long> {

    Optional<MockInterviewSession> findByIdAndUserId(Long id, Long userId);

    Page<MockInterviewSession> findByUserIdOrderByStartedAtDesc(Long userId, Pageable pageable);

    List<MockInterviewSession> findByUserIdAndStatusAndCompletedAtAfterOrderByCompletedAtAsc(
            Long userId, InterviewStatus status, LocalDateTime since);

    List<MockInterviewSession> findByUserIdAndStatus(Long userId, InterviewStatus status);
}
