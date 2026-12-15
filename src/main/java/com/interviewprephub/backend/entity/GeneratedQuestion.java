package com.interviewprephub.backend.entity;

import com.interviewprephub.backend.entity.enums.Difficulty;
import com.interviewprephub.backend.entity.enums.ExperienceLevel;
import com.interviewprephub.backend.entity.enums.QuestionSource;
import com.interviewprephub.backend.entity.enums.QuestionType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** An AI-generated interview question with a structured model answer, owned by one user. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "ai_generated_questions",
        uniqueConstraints = @UniqueConstraint(name = "uk_ai_generated_question_user_hash",
                columnNames = {"user_id", "content_hash"}),
        indexes = {
                @Index(name = "idx_ai_gen_q_user_created", columnList = "user_id, created_at"),
                @Index(name = "idx_ai_gen_q_user_tech_topic", columnList = "user_id, technology, topic")
        })
public class GeneratedQuestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(nullable = false, length = 80)
    private String technology;

    @Column(length = 150)
    private String topic;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Difficulty difficulty;

    @Enumerated(EnumType.STRING)
    @Column(name = "experience_level", length = 20)
    private ExperienceLevel experienceLevel;

    @Enumerated(EnumType.STRING)
    @Column(name = "question_type", nullable = false, length = 20)
    private QuestionType questionType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private QuestionSource source;

    @Column(name = "resume_id")
    private Long resumeId;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String question;

    @Column(columnDefinition = "TEXT")
    private String answer;

    @Column(columnDefinition = "TEXT")
    private String explanation;

    @Column(columnDefinition = "TEXT")
    private String example;

    /** JSON array of strings. */
    @Column(name = "follow_up_questions", columnDefinition = "TEXT")
    private String followUpQuestions;

    /** JSON array of strings. */
    @Column(name = "key_points", columnDefinition = "TEXT")
    private String keyPoints;

    /** Short note on what part of the resume a resume-based question targets. */
    @Column(name = "based_on", length = 300)
    private String basedOn;

    @Column(name = "content_hash", nullable = false, length = 64)
    private String contentHash;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
