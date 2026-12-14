package com.optimize.elykia.client.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Journal d'exécution d'une bascule annuelle (passage des clients actifs à Dormant — RG-12..RG-17).
 */
@Entity
@Table(name = "client_rollover_run")
@Getter
@Setter
public class ClientRolloverRun {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "target_year", nullable = false)
    private int targetYear;

    @Column(name = "cutoff_date", nullable = false)
    private LocalDate cutoffDate;

    @Column(name = "exclude_promoters", nullable = false)
    private boolean excludePromoters = true;

    @Column(name = "affected_count", nullable = false)
    private long affectedCount;

    @Column(name = "executed_at", nullable = false)
    private LocalDateTime executedAt;

    @Column(name = "executed_by", nullable = false, length = 100)
    private String executedBy;

    @Column(name = "note", length = 500)
    private String note;
}
