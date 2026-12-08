package com.optimize.elykia.tontine.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "tontine_collection_cancel_request")
@Getter
@Setter
@NoArgsConstructor
public class TontineCollectionCancelRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agency_id")
    private Long agencyId;

    @Column(name = "tontine_collection_id", nullable = false)
    private Long tontineCollectionId;

    @Column(name = "tontine_member_id", nullable = false)
    private Long tontineMemberId;

    @Column(name = "commercial_username", nullable = false, length = 120)
    private String commercialUsername;

    @Column(name = "amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal amount = TontineMoney.ZERO;

    @Column(name = "cotisation_date")
    private LocalDate cotisationDate;

    @Column(name = "received_on")
    private LocalDate receivedOn;

    @Column(name = "already_deposited", nullable = false)
    private Boolean alreadyDeposited = Boolean.FALSE;

    @Column(name = "deposit_reference", length = 120)
    private String depositReference;

    @Column(name = "reason", nullable = false, length = 500)
    private String reason;

    @Column(name = "attachment_url", length = 500)
    private String attachmentUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private TontineRequestStatus status = TontineRequestStatus.PENDING;

    @Column(name = "requested_by", nullable = false, length = 120)
    private String requestedBy;

    @Column(name = "requested_at", nullable = false)
    private LocalDateTime requestedAt;

    @Column(name = "decided_by", length = 120)
    private String decidedBy;

    @Column(name = "decided_at")
    private LocalDateTime decidedAt;

    @Column(name = "decision_note", length = 500)
    private String decisionNote;
}
