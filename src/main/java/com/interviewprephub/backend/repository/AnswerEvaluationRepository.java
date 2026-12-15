package com.interviewprephub.backend.repository;

import com.interviewprephub.backend.entity.AnswerEvaluation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface AnswerEvaluationRepository extends JpaRepository<AnswerEvaluation, Long> {

    Optional<AnswerEvaluation> findByIdAndUserId(Long id, Long userId);

    Page<AnswerEvaluation> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    List<AnswerEvaluation> findByUserIdAndCreatedAtAfterOrderByCreatedAtAsc(Long userId, LocalDateTime since);

    List<AnswerEvaluation> findByIdIn(List<Long> ids);

    long countByUserId(Long userId);
}
