package com.interviewprephub.backend.repository;

import com.interviewprephub.backend.entity.UserResume;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserResumeRepository extends JpaRepository<UserResume, Long> {

    Optional<UserResume> findByIdAndUserId(Long id, Long userId);

    List<UserResume> findByUserIdOrderByCreatedAtDesc(Long userId);

    long countByUserId(Long userId);
}
