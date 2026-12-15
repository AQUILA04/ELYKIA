package com.optimize.elykia.payroll.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "payroll_scale_rule")
@Getter
@Setter
public class PayrollScaleRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "scale_id", nullable = false)
    private PayrollRoleScale scale;

    @Enumerated(EnumType.STRING)
    @Column(name = "activity_type", nullable = false, length = 40)
    private PayrollActivityType activityType;

    @Enumerated(EnumType.STRING)
    @Column(name = "calc_mode", nullable = false, length = 30)
    private PayrollCalcMode calcMode = PayrollCalcMode.PERCENTAGE;

    @Column(name = "rate_percent", nullable = false, precision = 8, scale = 4)
    private BigDecimal ratePercent = BigDecimal.ZERO;

    @Column(name = "flat_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal flatAmount = BigDecimal.ZERO;

    @Column(name = "min_threshold", nullable = false, precision = 15, scale = 2)
    private BigDecimal minThreshold = BigDecimal.ZERO;

    @Column(name = "max_cap", precision = 15, scale = 2)
    private BigDecimal maxCap;

    @Column(name = "tier_json", columnDefinition = "text")
    private String tierJson;

    @Column(name = "active", nullable = false)
    private boolean active = true;
}
