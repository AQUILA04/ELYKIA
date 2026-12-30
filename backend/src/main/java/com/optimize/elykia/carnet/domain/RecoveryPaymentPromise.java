package com.optimize.elykia.carnet.domain;

import com.optimize.common.entities.entity.BaseEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "recovery_payment_promise")
@Getter
@Setter
@NoArgsConstructor
public class RecoveryPaymentPromise extends BaseEntity<String> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "sync_uid", nullable = false, unique = true)
    private UUID syncUid;

    @Column(name = "agency_id")
    private Long agencyId;

    @Column(name = "credit_id", nullable = false)
    private Long creditId;

    @Column(name = "client_id")
    private Long clientId;

    @Column(name = "visit_id")
    private Long visitId;

    @Column(name = "recovery_manager_username", nullable = false, length = 100)
    private String recoveryManagerUsername;

    @Column(name = "commercial_username", length = 100)
    private String commercialUsername;

    @Column(name = "client_name", length = 255)
    private String clientName;

    @Column(name = "credit_reference", length = 100)
    private String creditReference;

    @Column(name = "promised_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal promisedAmount;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 24)
    private RecoveryPromiseStatus status = RecoveryPromiseStatus.PENDING;

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;

    @Column(name = "amount_realized", nullable = false, precision = 15, scale = 2)
    private BigDecimal amountRealized = BigDecimal.ZERO;

    @Column(name = "note", columnDefinition = "TEXT")
    private String note;
}
