package com.optimize.elykia.tontine.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "tontine_membership_fee_payment")
@Getter
@Setter
@NoArgsConstructor
public class TontineMembershipFeePayment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agency_id")
    private Long agencyId;

    @Column(name = "membership_request_id")
    private Long membershipRequestId;

    @Column(name = "tontine_member_id")
    private Long tontineMemberId;

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(name = "tontine_session_id", nullable = false)
    private Long tontineSessionId;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount = TontineMoney.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TontineMemberRegistrationSource source;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TontineMembershipFeeChannel channel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TontineMembershipFeeStatus status = TontineMembershipFeeStatus.DUE;

    @Column(name = "commercial_username", length = 120)
    private String commercialUsername;

    @Column(name = "mobile_money_phone", length = 30)
    private String mobileMoneyPhone;

    @Column(name = "mobile_money_reference", length = 80)
    private String mobileMoneyReference;

    @Column(name = "paygate_payment_id", length = 80)
    private String paygatePaymentId;

    @Column(name = "merchant_reference", length = 80)
    private String merchantReference;

    @Column(length = 20)
    private String network;

    @Column(name = "collected_at")
    private LocalDateTime collectedAt;

    @Column(name = "collected_by", length = 120)
    private String collectedBy;

    @Column(name = "settlement_note", length = 500)
    private String settlementNote;

    @Column(name = "settled_at")
    private LocalDateTime settledAt;

    @Column(name = "settled_by", length = 120)
    private String settledBy;

    @Column(name = "cash_recorded", nullable = false)
    private boolean cashRecorded;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}
