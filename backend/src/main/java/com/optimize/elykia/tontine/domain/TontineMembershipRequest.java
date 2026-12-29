package com.optimize.elykia.tontine.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "tontine_membership_request")
@Getter
@Setter
@NoArgsConstructor
public class TontineMembershipRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agency_id")
    private Long agencyId;

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(name = "tontine_session_id", nullable = false)
    private Long tontineSessionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "frequency", nullable = false, length = 30)
    private TontineMemberFrequency frequency = TontineMemberFrequency.DAILY;

    @Column(name = "proposed_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal proposedAmount = TontineMoney.ZERO;

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private TontineRequestStatus status = TontineRequestStatus.PENDING;

    @Column(name = "assigned_commercial_username", length = 120)
    private String assignedCommercialUsername;

    @Column(name = "created_member_id")
    private Long createdMemberId;

    @Column(name = "requested_at", nullable = false)
    private LocalDateTime requestedAt;

    @Column(name = "decided_by", length = 120)
    private String decidedBy;

    @Column(name = "decided_at")
    private LocalDateTime decidedAt;

    @Column(name = "decision_note", length = 500)
    private String decisionNote;

    @Column(name = "tontine_pack_id")
    private Long tontinePackId;

    @Column(name = "membership_fee_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal membershipFeeAmount = TontineMoney.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "membership_fee_status", nullable = false, length = 30)
    private TontineMembershipFeeStatus membershipFeeStatus = TontineMembershipFeeStatus.NOT_REQUIRED;
}
