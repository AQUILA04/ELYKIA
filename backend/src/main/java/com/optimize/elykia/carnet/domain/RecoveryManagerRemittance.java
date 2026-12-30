package com.optimize.elykia.carnet.domain;

import com.optimize.common.entities.entity.BaseEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "recovery_manager_remittance")
@Getter
@Setter
@NoArgsConstructor
public class RecoveryManagerRemittance extends BaseEntity<String> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agency_id")
    private Long agencyId;

    @Column(name = "reference", nullable = false, unique = true, length = 50)
    private String reference;

    @Column(name = "authenticity_code", nullable = false, unique = true, length = 20)
    private String authenticityCode;

    @Column(name = "recovery_manager_username", nullable = false, length = 100)
    private String recoveryManagerUsername;

    @Column(name = "business_date", nullable = false)
    private LocalDate businessDate;

    @Column(name = "operations_count", nullable = false)
    private Integer operationsCount = 0;

    @Column(name = "expected_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal expectedAmount;

    @Column(name = "declared_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal declaredAmount;

    @Column(name = "received_amount", precision = 15, scale = 2)
    private BigDecimal receivedAmount;

    @Column(name = "gap_amount", precision = 15, scale = 2)
    private BigDecimal gapAmount;

    @Column(name = "ticketing_json", columnDefinition = "TEXT")
    private String ticketingJson;

    @Column(name = "commercial_breakdown_json", columnDefinition = "TEXT")
    private String commercialBreakdownJson;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 24)
    private RmRemittanceStatus status = RmRemittanceStatus.SUBMITTED;

    @Column(name = "received_by", length = 100)
    private String receivedBy;

    @Column(name = "received_at")
    private LocalDateTime receivedAt;

    @Column(name = "rejection_reason", columnDefinition = "TEXT")
    private String rejectionReason;

    @Column(name = "note", columnDefinition = "TEXT")
    private String note;
}
