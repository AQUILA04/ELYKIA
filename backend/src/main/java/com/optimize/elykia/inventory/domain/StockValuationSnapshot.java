package com.optimize.elykia.inventory.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "stock_valuation_snapshot",
        uniqueConstraints = @UniqueConstraint(name = "uq_stock_val_snap_period_article",
                columnNames = {"period_id", "article_id"}))
@Getter
@Setter
@NoArgsConstructor
public class StockValuationSnapshot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "period_id", nullable = false)
    private Long periodId;

    @Column(name = "agency_id", nullable = false)
    private Long agencyId;

    @Column(name = "article_id", nullable = false)
    private Long articleId;

    @Column(name = "on_hand_quantity", nullable = false)
    private Integer onHandQuantity = 0;

    @Column(name = "reserved_quantity", nullable = false)
    private Integer reservedQuantity = 0;

    @Column(name = "in_transit_quantity", nullable = false)
    private Integer inTransitQuantity = 0;

    @Column(name = "quarantine_quantity", nullable = false)
    private Integer quarantineQuantity = 0;

    @Column(name = "fifo_valuation", nullable = false)
    private Double fifoValuation = 0.0;

    @Column(name = "entries_quantity", nullable = false)
    private Integer entriesQuantity = 0;

    @Column(name = "releases_quantity", nullable = false)
    private Integer releasesQuantity = 0;

    @Column(name = "adjustments_quantity", nullable = false)
    private Integer adjustmentsQuantity = 0;

    @Column(name = "snapshot_at", nullable = false)
    private LocalDateTime snapshotAt = LocalDateTime.now(ZoneOffset.UTC);
}
