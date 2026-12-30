package com.optimize.elykia.carnet.domain;

import com.optimize.common.entities.entity.BaseEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "recovery_case_status")
@Getter
@Setter
@NoArgsConstructor
public class RecoveryCaseStatus extends BaseEntity<String> {

    @Id
    @Column(name = "credit_id")
    private Long creditId;

    @Column(name = "agency_id")
    private Long agencyId;

    @Column(name = "client_id")
    private Long clientId;

    @Column(name = "client_name", length = 255)
    private String clientName;

    @Column(name = "credit_reference", length = 100)
    private String creditReference;

    @Column(name = "commercial_username", length = 100)
    private String commercialUsername;

    @Enumerated(EnumType.STRING)
    @Column(name = "stage", nullable = false, length = 32)
    private RecoveryCaseStage stage = RecoveryCaseStage.NORMAL;

    @Column(name = "assigned_rm_username", length = 100)
    private String assignedRmUsername;

    @Column(name = "escalated_at")
    private LocalDateTime escalatedAt;

    @Column(name = "escalated_by", length = 100)
    private String escalatedBy;

    @Column(name = "escalation_reason", columnDefinition = "TEXT")
    private String escalationReason;

    @Column(name = "manager_decision", columnDefinition = "TEXT")
    private String managerDecision;

    @Column(name = "manager_decided_by", length = 100)
    private String managerDecidedBy;

    @Column(name = "manager_decided_at")
    private LocalDateTime managerDecidedAt;
}
