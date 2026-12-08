package com.optimize.elykia.tontine.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "tontine_admin_tool_approval")
@Getter
@Setter
@NoArgsConstructor
public class TontineAdminToolApproval {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agency_id")
    private Long agencyId;

    @Column(name = "tool_type", nullable = false, length = 40)
    private String toolType;

    @Column(name = "scope_label", nullable = false, length = 200)
    private String scopeLabel;

    @Column(name = "commercial_username", length = 120)
    private String commercialUsername;

    @Column(name = "session_year")
    private Integer sessionYear;

    @Column(name = "preview_summary", columnDefinition = "TEXT")
    private String previewSummary;

    @Column(name = "reason", nullable = false, length = 500)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private TontineAdminToolStatus status = TontineAdminToolStatus.REQUESTED;

    @Column(name = "requested_by", nullable = false, length = 120)
    private String requestedBy;

    @Column(name = "requested_at", nullable = false)
    private LocalDateTime requestedAt;

    @Column(name = "approved_by", length = 120)
    private String approvedBy;

    @Column(name = "approved_at")
    private LocalDateTime approvedAt;

    @Column(name = "decision_note", length = 500)
    private String decisionNote;

    @Column(name = "executed_at")
    private LocalDateTime executedAt;

    @Column(name = "execution_result", columnDefinition = "TEXT")
    private String executionResult;
}
