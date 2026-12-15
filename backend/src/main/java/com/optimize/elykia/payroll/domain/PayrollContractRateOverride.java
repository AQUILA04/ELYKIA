package com.optimize.elykia.payroll.domain;

import com.optimize.common.entities.entity.BaseEntity;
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

@Entity
@Table(name = "payroll_contract_rate_override")
@Getter
@Setter
public class PayrollContractRateOverride extends BaseEntity<String> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "staff_contract_id", nullable = false)
    private Long staffContractId;

    @Enumerated(EnumType.STRING)
    @Column(name = "activity_type", nullable = false, length = 40)
    private PayrollActivityType activityType;

    @Column(name = "override_rate", precision = 8, scale = 4)
    private BigDecimal overrideRate;

    @Column(name = "override_flat", precision = 15, scale = 2)
    private BigDecimal overrideFlat;

    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom;

    @Column(name = "effective_to")
    private LocalDate effectiveTo;

    @Column(name = "reason", length = 400)
    private String reason;
}
