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

/** Synthèse recalculable de la journée d'un commercial. */
@Entity
@Table(name = "commercial_cash_day", uniqueConstraints = @UniqueConstraint(columnNames = {"commercial_username", "business_date"}))
@Getter
@Setter
public class CommercialCashDay {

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
    @Column(nullable = false, length = 20)
    private CommercialCashDayState state;

    @Column(name = "amount_due", nullable = false, precision = 19, scale = 2)
    private BigDecimal amountDue = BigDecimal.ZERO;

    @Column(name = "amount_deposited", nullable = false, precision = 19, scale = 2)
    private BigDecimal amountDeposited = BigDecimal.ZERO;

    @Column(name = "gap_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal gapAmount = BigDecimal.ZERO;

    @Column(name = "end_of_day_signature")
    private String endOfDaySignature;

    @Column(name = "signed_at")
    private LocalDateTime signedAt;
}
