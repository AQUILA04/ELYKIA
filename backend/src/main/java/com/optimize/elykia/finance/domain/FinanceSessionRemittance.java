package com.optimize.elykia.finance.domain;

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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "finance_session_remittance")
@Getter
@Setter
public class FinanceSessionRemittance {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agency_id", nullable = false)
    private Long agencyId;

    @Column(name = "session_id", nullable = false)
    private Long sessionId;

    @Column(name = "cashier_username", nullable = false, length = 120)
    private String cashierUsername;

    @Column(name = "business_date", nullable = false)
    private LocalDate businessDate;

    @Column(name = "expected_cash", nullable = false, precision = 19, scale = 2)
    private BigDecimal expectedCash = BigDecimal.ZERO;

    @Column(name = "expected_flooz", nullable = false, precision = 19, scale = 2)
    private BigDecimal expectedFlooz = BigDecimal.ZERO;

    @Column(name = "expected_mixx", nullable = false, precision = 19, scale = 2)
    private BigDecimal expectedMixx = BigDecimal.ZERO;

    @Column(name = "recounted_cash", precision = 19, scale = 2)
    private BigDecimal recountedCash;

    @Column(name = "recounted_flooz", precision = 19, scale = 2)
    private BigDecimal recountedFlooz;

    @Column(name = "recounted_mixx", precision = 19, scale = 2)
    private BigDecimal recountedMixx;

    @Column(name = "gap_amount", precision = 19, scale = 2)
    private BigDecimal gapAmount;

    @Column(name = "gap_note", length = 500)
    private String gapNote;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RemittanceStatus status;

    @Column(name = "received_by", length = 120)
    private String receivedBy;

    @Column(name = "received_at")
    private LocalDateTime receivedAt;
}
