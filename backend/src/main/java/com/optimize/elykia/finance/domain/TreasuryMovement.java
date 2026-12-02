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
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "treasury_movement")
@Getter
@Setter
public class TreasuryMovement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agency_id", nullable = false)
    private Long agencyId;

    @Column(name = "business_date", nullable = false)
    private LocalDate businessDate;

    @Column(name = "from_account_id")
    private Long fromAccountId;

    @Column(name = "to_account_id")
    private Long toAccountId;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private TreasuryMovementNature nature;

    @Column(name = "source_type", length = 64)
    private String sourceType;

    @Column(name = "source_id", length = 120)
    private String sourceId;

    @Column(length = 120)
    private String reference;

    @Column(length = 500)
    private String note;

    @Column(name = "recorded_by", length = 120)
    private String recordedBy;

    @Column(name = "recorded_at", nullable = false)
    private LocalDateTime recordedAt;

    @Column(name = "slip_file_name", length = 255)
    private String slipFileName;

    @Column(name = "slip_content_type", length = 80)
    private String slipContentType;

    @Column(name = "slip_object_key", length = 255)
    private String slipObjectKey;
}
