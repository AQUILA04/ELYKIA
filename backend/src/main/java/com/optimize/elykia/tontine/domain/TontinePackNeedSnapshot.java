package com.optimize.elykia.tontine.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Instantané quotidien des besoins en articles pour les packs d'une édition (RG-31).
 */
@Entity
@Table(name = "tontine_pack_need_snapshot", uniqueConstraints = {
        @UniqueConstraint(name = "uq_tontine_pack_need_snapshot",
                columnNames = {"snapshot_date", "session_id", "agency_id", "article_id"})
})
@Getter
@Setter
public class TontinePackNeedSnapshot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "snapshot_date", nullable = false)
    private LocalDate snapshotDate;

    @Column(name = "session_id", nullable = false)
    private Long sessionId;

    @Column(name = "agency_id")
    private Long agencyId;

    @Column(name = "article_id", nullable = false)
    private Long articleId;

    @Column(name = "max_qty", nullable = false)
    private int maxQty;

    @Column(name = "probable_qty", nullable = false)
    private int probableQty;

    @Column(name = "warehouse_available", nullable = false)
    private int warehouseAvailable;

    @Column(name = "commercial_tontine_stock", nullable = false)
    private int commercialTontineStock;

    @Column(name = "pending_po_qty", nullable = false)
    private int pendingPoQty;

    @Column(name = "to_buy_qty", nullable = false)
    private int toBuyQty;

    @Column(name = "computed_at", nullable = false)
    private LocalDateTime computedAt;
}
