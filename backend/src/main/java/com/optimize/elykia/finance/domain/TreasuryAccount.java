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

@Entity
@Table(name = "treasury_account")
@Getter
@Setter
public class TreasuryAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agency_id", nullable = false)
    private Long agencyId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TreasuryAccountKind kind;

    @Column(nullable = false, length = 120)
    private String label;

    @Column(name = "external_reference", length = 120)
    private String externalReference;

    @Column(name = "cash_limit", precision = 19, scale = 2)
    private BigDecimal cashLimit;

    @Column(nullable = false)
    private boolean active = true;
}
