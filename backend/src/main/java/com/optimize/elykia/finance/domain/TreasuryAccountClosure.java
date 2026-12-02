package com.optimize.elykia.finance.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
@Table(name = "treasury_account_closure", uniqueConstraints = @UniqueConstraint(columnNames = {"account_id", "business_date"}))
@Getter
@Setter
public class TreasuryAccountClosure {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "account_id", nullable = false)
    private Long accountId;

    @Column(name = "business_date", nullable = false)
    private LocalDate businessDate;

    @Column(name = "calculated_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal calculatedAmount = BigDecimal.ZERO;

    @Column(name = "counted_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal countedAmount = BigDecimal.ZERO;

    @Column(name = "gap_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal gapAmount = BigDecimal.ZERO;

    @Column(length = 500)
    private String note;

    @Column(name = "closed_by", length = 120)
    private String closedBy;

    @Column(name = "closed_at")
    private LocalDateTime closedAt;

    @Column(name = "closed_by_agency_closure", nullable = false)
    private boolean closedByAgencyClosure;
}
