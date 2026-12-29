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
@Table(name = "payroll_daily_earning_line")
@Getter
@Setter
public class PayrollDailyEarningLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "daily_earning_id", nullable = false)
    private PayrollDailyEarning dailyEarning;

    @Enumerated(EnumType.STRING)
    @Column(name = "activity_type", nullable = false, length = 40)
    private PayrollActivityType activityType;

    @Column(name = "source_reference", length = 120)
    private String sourceReference;

    @Column(name = "base_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal baseAmount = BigDecimal.ZERO;

    @Column(name = "applied_rate", nullable = false, precision = 8, scale = 4)
    private BigDecimal appliedRate = BigDecimal.ZERO;

    @Column(name = "earned_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal earnedAmount = BigDecimal.ZERO;

    @Column(name = "scale_rule_id")
    private Long scaleRuleId;

    /** Part qui attend le versement à la caisse : elle n'est pas payable. */
    @Column(name = "pending_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal pendingAmount = BigDecimal.ZERO;

    /** Part déjà prise dans une campagne validée. */
    @Column(name = "paid_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal paidAmount = BigDecimal.ZERO;

    /** Écart constaté après le gel de la journée (annulation ou pièce arrivée en retard). */
    @Column(name = "correction", nullable = false)
    private boolean correction;

    /** Ce qu'une campagne doit encore payer ; négatif après une annulation d'un montant déjà payé. */
    @JsonIgnore
    public BigDecimal getPayableAmount() {
        return earnedAmount.subtract(pendingAmount).subtract(paidAmount);
    }
}
