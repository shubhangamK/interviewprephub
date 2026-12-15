package com.interviewprephub.backend.entity;

import com.interviewprephub.backend.entity.enums.Difficulty;
import com.interviewprephub.backend.entity.enums.QuestionType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "mock_interview_turns",
        uniqueConstraints = @UniqueConstraint(name = "uk_mock_turn_session_number",
                columnNames = {"session_id", "turn_number"}),
        indexes = @Index(name = "idx_mock_turn_session", columnList = "session_id"))
public class MockInterviewTurn {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "session_id", nullable = false)
    private Long sessionId;

    @Column(name = "turn_number", nullable = false)
    private Integer turnNumber;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String question;

    @Enumerated(EnumType.STRING)
    @Column(name = "question_type", length = 20)
    private QuestionType questionType;

    @Column(length = 150)
    private String topic;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Difficulty difficulty;

    @Column(columnDefinition = "TEXT")
    private String answer;

    @Column(name = "evaluation_id")
    private Long evaluationId;

    private Integer score;

    @Column(name = "asked_at", nullable = false)
    private LocalDateTime askedAt;

    @Column(name = "answered_at")
    private LocalDateTime answeredAt;
}
