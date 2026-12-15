package com.interviewprephub.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "learning_roadmaps", indexes = @Index(name = "idx_roadmap_user_created", columnList = "user_id, created_at"))
public class LearningRoadmap {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "target_role", length = 100)
    private String targetRole;

    @Column(nullable = false)
    private Integer weeks;

    @Column(name = "hours_per_week")
    private Integer hoursPerWeek;

    /** JSON snapshot of the performance insights the roadmap was based on. */
    @Column(name = "insights_snapshot", columnDefinition = "TEXT")
    private String insightsSnapshot;

    /** JSON roadmap returned by the AI (validated). */
    @Column(name = "roadmap_json", nullable = false, columnDefinition = "TEXT")
    private String roadmapJson;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
