package com.interviewprephub.backend.repository;

import com.interviewprephub.backend.entity.LearningRoadmap;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface LearningRoadmapRepository extends JpaRepository<LearningRoadmap, Long> {

    Optional<LearningRoadmap> findFirstByUserIdOrderByCreatedAtDesc(Long userId);
}
