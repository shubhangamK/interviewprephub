package com.interviewprephub.backend.repository;

import com.interviewprephub.backend.entity.MockInterviewTurn;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface MockInterviewTurnRepository extends JpaRepository<MockInterviewTurn, Long> {

    List<MockInterviewTurn> findBySessionIdOrderByTurnNumberAsc(Long sessionId);
}
