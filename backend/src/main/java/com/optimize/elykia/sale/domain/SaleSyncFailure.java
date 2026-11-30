package com.optimize.elykia.sale.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** Ligne d'historique : une vente synchronisée a reçu un HTTP 400. */
@Entity
@Table(name = "sale_sync_failure")
@Getter
@Setter
public class SaleSyncFailure {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agency_id")
    private Long agencyId;

    @Column(name = "commercial_username", length = 120)
    private String commercialUsername;

    @Column(name = "sale_reference", length = 80)
    private String saleReference;

    @Column(nullable = false, length = 200)
    private String path;

    @Column(nullable = false, length = 500)
    private String message;

    @Column(name = "occurred_at", nullable = false)
    private LocalDateTime occurredAt;
}
