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
@Table(name = "finance_manager_remittance")
@Getter
@Setter
public class FinanceManagerRemittance {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agency_id", nullable = false)
    private Long agencyId;

    @jakarta.persistence.Column(name = "document_number", length = 80)
    private String documentNumber;

    @Column(name = "period_start", nullable = false)
    private LocalDate periodStart;

    @Column(name = "period_end", nullable = false)
    private LocalDate periodEnd;

    @Column(name = "calculated_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal calculatedAmount = BigDecimal.ZERO;

    @Column(name = "counted_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal countedAmount = BigDecimal.ZERO;

    @Column(name = "recounted_amount", precision = 19, scale = 2)
    private BigDecimal recountedAmount;

    @Column(name = "gap_note", length = 500)
    private String gapNote;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RemittanceStatus status;

    @Column(name = "declared_by_manager", nullable = false)
    private boolean declaredByManager;

    @Column(name = "submitted_by", nullable = false, length = 120)
    private String submittedBy;

    @Column(name = "received_by", length = 120)
    private String receivedBy;

    @Column(name = "movement_id")
    private Long movementId;

    @Column(name = "submitted_at", nullable = false)
    private LocalDateTime submittedAt;

    @Column(name = "received_at")
    private LocalDateTime receivedAt;
}
