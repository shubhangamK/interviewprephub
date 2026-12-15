package com.interviewprephub.backend.entity;

import com.interviewprephub.backend.entity.enums.Difficulty;
import com.interviewprephub.backend.entity.enums.ExperienceLevel;
import com.interviewprephub.backend.entity.enums.InterviewStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "mock_interview_sessions", indexes = {
        @Index(name = "idx_mock_session_user_started", columnList = "user_id, started_at")
})
public class MockInterviewSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "target_role", nullable = false, length = 100)
    private String role;

    @Column(nullable = false, length = 80)
    private String technology;

    @Enumerated(EnumType.STRING)
    @Column(name = "experience_level", length = 20)
    private ExperienceLevel experienceLevel;

    @Enumerated(EnumType.STRING)
    @Column(name = "initial_difficulty", nullable = false, length = 20)
    private Difficulty initialDifficulty;

    @Enumerated(EnumType.STRING)
    @Column(name = "current_difficulty", nullable = false, length = 20)
    private Difficulty currentDifficulty;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private InterviewStatus status;

    @Column(name = "total_questions", nullable = false)
    private Integer totalQuestions;

    @Column(name = "questions_answered", nullable = false)
    private Integer questionsAnswered = 0;

    @Column(name = "average_score")
    private Double averageScore;

    /** JSON final report. */
    @Column(columnDefinition = "TEXT")
    private String report;

    @Column(name = "started_at", nullable = false)
    private LocalDateTime startedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    /** Optimistic locking prevents double-submitting the same answer concurrently. */
    @Version
    private Long version;
}
