package com.optimize.elykia.carnet.domain;

import com.optimize.common.entities.entity.BaseEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "recovery_manager_operation")
@Getter
@Setter
@NoArgsConstructor
public class RecoveryManagerOperation extends BaseEntity<String> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agency_id")
    private Long agencyId;

    @Column(nullable = false)
    private String recoveryManagerUsername;

    @Column(nullable = false)
    private String commercialUsername;

    @Column(nullable = false)
    private Long creditId;

    private Long creditTimelineId;

    @Column(nullable = false)
    private Double amountCollected;

    @Column(nullable = false)
    private Boolean isPartial = false;

    @Column(nullable = false)
    private Double originalAmountRemaining;

    @Column(nullable = false)
    private LocalDate operationDate;

    @Column(unique = true, nullable = false)
    private String reference;

    private String clientName;
    private String creditReference;

    @Column(name = "receipt_number", length = 40)
    private String receiptNumber;

    @Column(name = "authenticity_code", length = 20, unique = true)
    private String authenticityCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private RecoveryManagerOperationStatus status = RecoveryManagerOperationStatus.ACTIVE;

    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;

    @Column(name = "cancelled_by", length = 100)
    private String cancelledBy;

    @Column(name = "cancellation_reason", columnDefinition = "TEXT")
    private String cancellationReason;

    @Column(name = "remittance_id")
    private Long remittanceId;
}
