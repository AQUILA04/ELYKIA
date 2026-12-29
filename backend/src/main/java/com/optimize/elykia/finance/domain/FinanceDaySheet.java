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
@Table(name = "finance_day_sheet", uniqueConstraints = @UniqueConstraint(columnNames = {
        "agency_id", "commercial_username", "business_date"}))
@Getter
@Setter
public class FinanceDaySheet {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agency_id", nullable = false)
    private Long agencyId;

    @Column(name = "commercial_username", nullable = false, length = 120)
    private String commercialUsername;

    @Column(name = "business_date", nullable = false)
    private LocalDate businessDate;

    @Column(name = "credit_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal creditAmount = BigDecimal.ZERO;

    @Column(name = "tontine_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal tontineAmount = BigDecimal.ZERO;

    @Column(name = "adhesion_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal adhesionAmount = BigDecimal.ZERO;

    @Column(name = "field_control_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal fieldControlAmount = BigDecimal.ZERO;

    @Column(name = "tontine_membership_fee_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal tontineMembershipFeeAmount = BigDecimal.ZERO;

    @Column(length = 500)
    private String note;

    @Column(name = "signed_at", nullable = false)
    private LocalDateTime signedAt;
}
