package com.optimize.elykia.finance.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
@Table(name = "cash_count")
@Getter
@Setter
public class CashCount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agency_id", nullable = false)
    private Long agencyId;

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

    @Column(name = "counted_by", nullable = false, length = 120)
    private String countedBy;

    @Column(name = "counted_at", nullable = false)
    private LocalDateTime countedAt;

    @OneToMany(mappedBy = "cashCount", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<CashCountLine> lines = new ArrayList<>();
}
