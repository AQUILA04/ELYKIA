package com.optimize.elykia.ai.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "ai_query_log")
@Getter
@Setter
@NoArgsConstructor
public class AiQueryLog {

    @Id
    @Column(columnDefinition = "uuid")
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(length = 100)
    private String username;

    @Column(name = "conversation_id", columnDefinition = "uuid")
    private UUID conversationId;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String question;

    @Column(length = 20)
    private String intent;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "sql_text", columnDefinition = "TEXT")
    private String sqlText;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "duration_ms")
    private Long durationMs;

    @Column(name = "sources_hit")
    private Integer sourcesHit;

    @Column(name = "row_count")
    private Integer rowCount;

    @Column(length = 40)
    private String provider;

    @Column(length = 120)
    private String model;

    @Column(name = "prompt_tokens")
    private Integer promptTokens;

    @Column(name = "completion_tokens")
    private Integer completionTokens;

    @Column(name = "total_tokens")
    private Integer totalTokens;

    @Column(name = "estimated_cost_usd", precision = 12, scale = 6)
    private java.math.BigDecimal estimatedCostUsd;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
