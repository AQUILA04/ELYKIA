package com.optimize.elykia.tontine.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "tontine_member_settlement")
@Getter
@Setter
@NoArgsConstructor
public class TontineMemberSettlement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agency_id")
    private Long agencyId;

    @Column(name = "tontine_member_id", nullable = false, unique = true)
    private Long tontineMemberId;

    @Column(name = "tontine_session_id", nullable = false)
    private Long tontineSessionId;

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(name = "commercial_username", length = 120)
    private String commercialUsername;

    @Column(name = "gross_contribution", nullable = false, precision = 19, scale = 2)
    private BigDecimal grossContribution = TontineMoney.ZERO;

    @Column(name = "society_share_retained", nullable = false, precision = 19, scale = 2)
    private BigDecimal societyShareRetained = TontineMoney.ZERO;

    @Column(name = "net_credited", nullable = false, precision = 19, scale = 2)
    private BigDecimal netCredited = TontineMoney.ZERO;

    @Column(name = "reason", nullable = false, length = 500)
    private String reason;

    @Column(name = "reference", nullable = false, unique = true, length = 80)
    private String reference;

    @Column(name = "client_account_movement_id")
    private Long clientAccountMovementId;

    @Column(name = "treasury_voucher_reference", nullable = false, length = 80)
    private String treasuryVoucherReference;

    @Column(name = "decided_by", nullable = false, length = 120)
    private String decidedBy;

    @Column(name = "decided_at", nullable = false)
    private LocalDateTime decidedAt;
}
