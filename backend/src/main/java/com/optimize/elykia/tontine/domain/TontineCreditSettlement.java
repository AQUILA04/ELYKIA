package com.optimize.elykia.tontine.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "tontine_credit_settlement")
@Getter
@Setter
@NoArgsConstructor
public class TontineCreditSettlement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tontine_member_id", nullable = false)
    private TontineMember tontineMember;

    @Column(name = "credit_id", nullable = false)
    private Long creditId;

    @Column(name = "tontine_delivery_id")
    private Long tontineDeliveryId;

    @Column(name = "amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "recovery_timeline_id")
    private Long recoveryTimelineId;

    @Column(name = "settled_at", nullable = false)
    private LocalDateTime settledAt;

    @Column(name = "settled_by", length = 120)
    private String settledBy;

    @Column(name = "reversed", nullable = false)
    private boolean reversed = false;

    @Column(name = "reversed_at")
    private LocalDateTime reversedAt;

    @Column(name = "reversed_by", length = 120)
    private String reversedBy;

    @Column(name = "idempotency_key", unique = true, length = 160)
    private String idempotencyKey;
}
