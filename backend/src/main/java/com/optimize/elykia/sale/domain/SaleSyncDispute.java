package com.optimize.elykia.sale.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Ancien dossier de litige. Conservé en base jusqu'à la migration de production.
 * Les nouveaux refus sont dans {@link SaleSyncFailure}.
 */
@Deprecated(since = "2.25.0", forRemoval = true)
@Entity
@Table(name = "sale_sync_dispute")
@Getter
@Setter
public class SaleSyncDispute {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agency_id")
    private Long agencyId;

    @Column(name = "sale_reference", nullable = false, length = 80)
    private String saleReference;

    @Column(name = "commercial_username", length = 120)
    private String commercialUsername;

    @Column(nullable = false, length = 500)
    private String reason;

    @Column(length = 4000)
    private String payload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SaleSyncDisputeStatus status;

    @Column(name = "opened_at", nullable = false)
    private LocalDateTime openedAt;

    @Column(name = "decided_by", length = 120)
    private String decidedBy;

    @Column(name = "decided_at")
    private LocalDateTime decidedAt;

    @Column(name = "decision_note", length = 500)
    private String decisionNote;
}
