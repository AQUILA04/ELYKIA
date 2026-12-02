package com.optimize.elykia.finance.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "finance_deposit")
@Getter
@Setter
public class FinanceDeposit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agency_id", nullable = false)
    private Long agencyId;

    @Column(name = "commercial_username", nullable = false, length = 120)
    private String commercialUsername;

    @Column(name = "receipt_number", length = 32)
    private String receiptNumber;

    @Column(name = "authenticity_code", length = 16)
    private String authenticityCode;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    @Column(name = "surplus_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal surplusAmount = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private FinanceDepositStatus status;

    @Column(name = "received_by", length = 120)
    private String receivedBy;

    @Column(name = "business_date", nullable = false)
    private LocalDate businessDate;

    @Column(name = "received_at", nullable = false)
    private LocalDateTime receivedAt;

    @Column(name = "idempotency_key", nullable = false, length = 160)
    private String idempotencyKey;

    @Column(name = "treasury_movement_id")
    private Long treasuryMovementId;

    @Column(name = "cash_count_id")
    private Long cashCountId;

    @OneToMany(mappedBy = "deposit", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<FinanceDepositPayment> payments = new ArrayList<>();

    @OneToMany(mappedBy = "deposit", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<FinanceDepositBill> bills = new ArrayList<>();

    @OneToMany(mappedBy = "deposit", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<FinanceDepositAllocation> allocations = new ArrayList<>();
}
