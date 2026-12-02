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
@Table(name = "finance_month_closure", uniqueConstraints = @UniqueConstraint(columnNames = {"agency_id", "month_start"}))
@Getter
@Setter
public class FinanceMonthClosure {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agency_id", nullable = false)
    private Long agencyId;

    @Column(name = "month_start", nullable = false)
    private LocalDate monthStart;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private FinanceMonthStatus status = FinanceMonthStatus.OPEN;

    @Column(name = "statement_balance", precision = 19, scale = 2)
    private BigDecimal statementBalance;

    @Column(name = "bank_balance", precision = 19, scale = 2)
    private BigDecimal bankBalance;

    @Column(name = "gap_amount", precision = 19, scale = 2)
    private BigDecimal gapAmount;

    @Column(name = "gap_note", length = 500)
    private String gapNote;

    @Column(name = "closed_by", length = 120)
    private String closedBy;

    @Column(name = "closed_at")
    private LocalDateTime closedAt;

    @Column(name = "reopen_reason", length = 500)
    private String reopenReason;
}
