package com.optimize.elykia.inventory.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Offre crédit ou comptant d'un pack du catalogue. Base seulement : aucune n'est publiable ni vendable.
 * Les offres tontine restent dans {@code tontine_pack}.
 */
@Entity
@Table(name = "pack_offer")
@Getter
@Setter
public class PackOffer {

    public static final String DRAFT = "DRAFT";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "catalog_pack_id", nullable = false)
    private Long catalogPackId;

    @Column(name = "catalog_pack_version_id", nullable = false)
    private Long catalogPackVersionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "operation", nullable = false, length = 20)
    private PackOperation operation;

    @Column(name = "agency_id")
    private Long agencyId;

    @Column(name = "period_start")
    private LocalDate periodStart;

    @Column(name = "period_end")
    private LocalDate periodEnd;

    @Column(name = "pack_price", nullable = false, precision = 19, scale = 2)
    private BigDecimal packPrice;

    @Column(name = "status", nullable = false, length = 20)
    private String status = DRAFT;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "created_by", length = 120)
    private String createdBy;
}
