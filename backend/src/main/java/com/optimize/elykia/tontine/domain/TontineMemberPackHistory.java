package com.optimize.elykia.tontine.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Historique des changements de pack d'un membre tontine (dans le délai ou soumis au gestionnaire — RG-15, CH-08).
 */
@Entity
@Table(name = "tontine_member_pack_history")
@Getter
@Setter
public class TontineMemberPackHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tontine_member_id", nullable = false)
    private Long tontineMemberId;

    @Column(name = "old_pack_id")
    private Long oldPackId;

    @Column(name = "new_pack_id")
    private Long newPackId;

    @Column(name = "reason", length = 500)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private TontinePackChangeStatus status = TontinePackChangeStatus.APPLIED;

    @Column(name = "requested_by", nullable = false, length = 120)
    private String requestedBy;

    @Column(name = "approved_by", length = 120)
    private String approvedBy;

    @Column(name = "occurred_at", nullable = false)
    private LocalDateTime occurredAt;

    @Column(name = "regularization_amount", precision = 19, scale = 2)
    private java.math.BigDecimal regularizationAmount;

    @Column(name = "regularization_collection_id")
    private Long regularizationCollectionId;
}
