package com.optimize.elykia.tontine.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Pack suivi par un membre : une ligne par offre d'édition, avec sa mise et sa date de début. */
@Entity
@Table(name = "tontine_member_pack")
@Getter
@Setter
public class TontineMemberPack {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tontine_member_id", nullable = false)
    private Long tontineMemberId;

    @Column(name = "pack_id", nullable = false)
    private Long packId;

    @Column(name = "daily_stake", nullable = false, precision = 19, scale = 2)
    private BigDecimal dailyStake;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "ended_at")
    private LocalDateTime endedAt;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "created_by", nullable = false, length = 120)
    private String createdBy;
}
