package com.optimize.elykia.tontine.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Demande de substitution d'un article d'une livraison pack (magasinier → gestionnaire — RG-28, RG-42, CH-11).
 */
@Entity
@Table(name = "tontine_pack_substitution_request")
@Getter
@Setter
public class TontinePackSubstitutionRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "delivery_id", nullable = false)
    private Long deliveryId;

    @Column(name = "original_article_id", nullable = false)
    private Long originalArticleId;

    @Column(name = "replacement_article_id", nullable = false)
    private Long replacementArticleId;

    @Column(name = "quantity", nullable = false)
    private int quantity = 1;

    @Column(name = "reason", nullable = false, length = 500)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private TontinePackSubstitutionStatus status = TontinePackSubstitutionStatus.PENDING;

    @Column(name = "requested_by", nullable = false, length = 120)
    private String requestedBy;

    @Column(name = "decided_by", length = 120)
    private String decidedBy;

    @Column(name = "decided_at")
    private LocalDateTime decidedAt;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}
