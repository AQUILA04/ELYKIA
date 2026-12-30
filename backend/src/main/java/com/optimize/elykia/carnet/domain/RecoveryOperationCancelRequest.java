package com.optimize.elykia.carnet.domain;

import com.optimize.common.entities.entity.BaseEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "recovery_operation_cancel_request")
@Getter
@Setter
@NoArgsConstructor
public class RecoveryOperationCancelRequest extends BaseEntity<String> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agency_id")
    private Long agencyId;

    @Column(name = "operation_id", nullable = false)
    private Long operationId;

    @Column(name = "credit_id", nullable = false)
    private Long creditId;

    @Column(name = "credit_reference", length = 100)
    private String creditReference;

    @Column(name = "client_name", length = 255)
    private String clientName;

    @Column(name = "amount_collected", nullable = false, precision = 15, scale = 2)
    private BigDecimal amountCollected;

    @Column(name = "requested_by", nullable = false, length = 100)
    private String requestedBy;

    @Column(name = "requested_at", nullable = false)
    private LocalDateTime requestedAt;

    @Column(name = "reason", nullable = false, columnDefinition = "TEXT")
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 24)
    private RmCancelRequestStatus status = RmCancelRequestStatus.PENDING;

    @Column(name = "decided_by", length = 100)
    private String decidedBy;

    @Column(name = "decided_at")
    private LocalDateTime decidedAt;

    @Column(name = "decision_note", columnDefinition = "TEXT")
    private String decisionNote;
}
