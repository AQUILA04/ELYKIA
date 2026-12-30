package com.optimize.elykia.payroll.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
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
@Table(name = "payroll_daily_earning")
@Getter
@Setter
public class PayrollDailyEarning {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "staff_member_id", nullable = false)
    private Long staffMemberId;

    @Column(name = "agency_id")
    private Long agencyId;

    @Column(name = "business_date", nullable = false)
    private LocalDate businessDate;

    @Column(name = "commercial_username", length = 60)
    private String commercialUsername;

    @Column(name = "gross_variable", nullable = false, precision = 15, scale = 2)
    private BigDecimal grossVariable = BigDecimal.ZERO;

    @Column(name = "adjustments_total", nullable = false, precision = 15, scale = 2)
    private BigDecimal adjustmentsTotal = BigDecimal.ZERO;

    @Column(name = "net_variable", nullable = false, precision = 15, scale = 2)
    private BigDecimal netVariable = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private PayrollEarningStatus status = PayrollEarningStatus.PROVISIONAL;

    @Column(name = "frozen_at")
    private LocalDateTime frozenAt;

    @Column(name = "payroll_run_id")
    private Long payrollRunId;

    @Column(name = "calculated_at", nullable = false)
    private LocalDateTime calculatedAt;

    @OneToMany(mappedBy = "dailyEarning", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    private List<PayrollDailyEarningLine> lines = new ArrayList<>();

    public BigDecimal getPendingAmount() {
        return lines.stream().map(PayrollDailyEarningLine::getPendingAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public void addLine(PayrollDailyEarningLine line) {
        line.setDailyEarning(this);
        this.lines.add(line);
    }
}
