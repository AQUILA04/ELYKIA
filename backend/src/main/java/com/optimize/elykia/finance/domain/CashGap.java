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

@Entity
@Table(name = "cash_gap", uniqueConstraints = @UniqueConstraint(columnNames = {
        "agency_id", "commercial_username", "business_date"}))
@Getter
@Setter
public class CashGap {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agency_id", nullable = false)
    private Long agencyId;

    @Column(name = "commercial_username", nullable = false, length = 120)
    private String commercialUsername;

    @Column(name = "business_date", nullable = false)
    private LocalDate businessDate;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    @Column(name = "covered_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal coveredAmount = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CashGapStatus status;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private CashGapDecision decision;

    @Column(name = "defer_until")
    private LocalDate deferUntil;

    @Column(name = "debt_reference", length = 40)
    private String debtReference;

    @Column(length = 500)
    private String note;

    @Column(name = "decided_by", length = 120)
    private String decidedBy;

    @Column(name = "decided_at")
    private LocalDateTime decidedAt;
}
