package com.interviewprephub.backend.entity;

import com.interviewprephub.backend.entity.enums.Difficulty;
import com.interviewprephub.backend.entity.enums.QuestionType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** Persisted AI evaluation of a user's answer, used for history, insights and progress. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "ai_answer_evaluations", indexes = {
        @Index(name = "idx_ai_eval_user_created", columnList = "user_id, created_at"),
        @Index(name = "idx_ai_eval_user_tech_topic", columnList = "user_id, technology, topic")
})
public class AnswerEvaluation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "question_id")
    private Long questionId;

    @Column(name = "mock_session_id")
    private Long mockSessionId;

    @Column(name = "question_text", nullable = false, columnDefinition = "TEXT")
    private String questionText;

    @Column(name = "answer_text", nullable = false, columnDefinition = "TEXT")
    private String answerText;

    @Column(length = 80)
    private String technology;

    @Column(length = 150)
    private String topic;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private Difficulty difficulty;

    @Enumerated(EnumType.STRING)
    @Column(name = "question_type", length = 20)
    private QuestionType questionType;

    @Column(name = "overall_score", nullable = false)
    private Integer overallScore;

    @Column(name = "correctness_score")
    private Integer correctnessScore;

    @Column(name = "completeness_score")
    private Integer completenessScore;

    @Column(name = "depth_score")
    private Integer depthScore;

    @Column(name = "clarity_score")
    private Integer clarityScore;

    @Column(name = "relevance_score")
    private Integer relevanceScore;

    /** JSON arrays of strings. */
    @Column(columnDefinition = "TEXT")
    private String strengths;

    @Column(columnDefinition = "TEXT")
    private String weaknesses;

    @Column(name = "missing_concepts", columnDefinition = "TEXT")
    private String missingConcepts;

    @Column(columnDefinition = "TEXT")
    private String improvements;

    @Column(name = "ideal_answer", columnDefinition = "TEXT")
    private String idealAnswer;

    @Column(columnDefinition = "TEXT")
    private String summary;

    /** JSON object for coding questions: correctness, edge cases, complexity. */
    @Column(name = "coding_analysis", columnDefinition = "TEXT")
    private String codingAnalysis;

    @Column(length = 30)
    private String provider;

    @Column(length = 80)
    private String model;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
