package com.optimize.elykia.tontine.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "tontine_session_closure")
@Getter
@Setter
@NoArgsConstructor
public class TontineSessionClosure {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tontine_session_id", nullable = false)
    private Long tontineSessionId;

    @Column(name = "agency_id")
    private Long agencyId;

    @Enumerated(EnumType.STRING)
    @Column(name = "action_type", nullable = false, length = 30)
    private TontineSessionClosureAction actionType;

    @Column(name = "checks_json", columnDefinition = "TEXT")
    private String checksJson;

    @Column(name = "blocking_count", nullable = false)
    private Integer blockingCount = 0;

    @Column(name = "warning_count", nullable = false)
    private Integer warningCount = 0;

    @Column(name = "result_status", nullable = false, length = 30)
    private String resultStatus;

    @Column(name = "performed_by", nullable = false, length = 120)
    private String performedBy;

    @Column(name = "performed_at", nullable = false)
    private LocalDateTime performedAt;

    @Column(name = "reason", length = 500)
    private String reason;

    @Column(name = "total_members", nullable = false)
    private Integer totalMembers = 0;

    @Column(name = "total_savings", nullable = false, precision = 19, scale = 2)
    private BigDecimal totalSavings = TontineMoney.ZERO;

    @Column(name = "total_society_share", nullable = false, precision = 19, scale = 2)
    private BigDecimal totalSocietyShare = TontineMoney.ZERO;

    @Column(name = "total_available", nullable = false, precision = 19, scale = 2)
    private BigDecimal totalAvailable = TontineMoney.ZERO;
}
