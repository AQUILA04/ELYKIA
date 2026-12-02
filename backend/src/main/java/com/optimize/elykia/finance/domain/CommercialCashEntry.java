package com.optimize.elykia.finance.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Ligne du registre « à verser ». Le montant est signé : une annulation est négative. */
@Entity
@Table(name = "commercial_cash_entry", uniqueConstraints = @UniqueConstraint(columnNames = "idempotency_key"))
@Getter
@Setter
public class CommercialCashEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agency_id", nullable = false)
    private Long agencyId;

    @Column(name = "commercial_username", nullable = false, length = 120)
    private String commercialUsername;

    @Column(name = "business_date", nullable = false)
    private LocalDate businessDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private CommercialCashCategory category;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "source_type", nullable = false, length = 64)
    private String sourceType;

    @Column(name = "source_id", nullable = false, length = 120)
    private String sourceId;

    @Column(name = "idempotency_key", nullable = false, length = 160)
    private String idempotencyKey;

    /** Date réelle de l'encaissement quand elle tombait sur une journée close et qu'il a été inscrit plus tard. */
    @Column(name = "original_business_date")
    private LocalDate originalBusinessDate;

    @Column(name = "recorded_by", length = 120)
    private String recordedBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}
