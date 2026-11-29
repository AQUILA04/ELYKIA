package com.optimize.elykia.inventory.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * Position transactionnelle du stock magasin par agence et par article.
 * Invariants :
 * - {@code onHandQuantity >= 0}
 * - {@code 0 <= reservedQuantity <= onHandQuantity}
 * - {@code availableQuantity() == onHandQuantity - reservedQuantity >= 0}
 */
@Entity
@Table(name = "warehouse_stock_position",
        uniqueConstraints = @UniqueConstraint(name = "uq_warehouse_stock_position",
                columnNames = {"agency_id", "article_id"}))
@Getter
@Setter
@NoArgsConstructor
public class WarehouseStockPosition {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agency_id", nullable = false)
    private Long agencyId;

    @Column(name = "article_id", nullable = false)
    private Long articleId;

    @Column(name = "on_hand_quantity", nullable = false)
    private Integer onHandQuantity = 0;

    @Column(name = "reserved_quantity", nullable = false)
    private Integer reservedQuantity = 0;

    @Column(name = "reorder_point")
    private Integer reorderPoint;

    @Column(name = "optimal_stock_level")
    private Integer optimalStockLevel;

    @Column(name = "last_restock_date")
    private LocalDate lastRestockDate;

    @Column(name = "in_transit_quantity", nullable = false)
    private Integer inTransitQuantity = 0;

    @Column(name = "quarantine_quantity", nullable = false)
    private Integer quarantineQuantity = 0;

    @Column(name = "frozen_by_count_id")
    private Long frozenByCountId;

    @Column(name = "min_quantity")
    private Integer minQuantity;

    @Column(name = "max_quantity")
    private Integer maxQuantity;

    @Column(name = "safety_stock")
    private Integer safetyStock;

    @Column(name = "lead_time_days")
    private Integer leadTimeDays;

    @Column(name = "bin_location", length = 64)
    private String binLocation;

    @Column(name = "abc_class", length = 1)
    private String abcClass;

    @Column(name = "avg_daily_out_30d", nullable = false)
    private Double avgDailyOut30d = 0.0;

    @Column(name = "last_out_at")
    private LocalDateTime lastOutAt;

    @Column(name = "coverage_days")
    private Integer coverageDays;

    @Enumerated(EnumType.STRING)
    @Column(name = "stock_state", nullable = false, length = 30)
    private StockState stockState = StockState.NORMAL;

    @Version
    @Column(name = "version", nullable = false)
    private Long version = 0L;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public static WarehouseStockPosition open(Long agencyId, Long articleId) {
        WarehouseStockPosition pos = new WarehouseStockPosition();
        pos.agencyId = agencyId;
        pos.articleId = articleId;
        pos.onHandQuantity = 0;
        pos.reservedQuantity = 0;
        pos.inTransitQuantity = 0;
        pos.quarantineQuantity = 0;
        pos.avgDailyOut30d = 0.0;
        pos.stockState = StockState.OUT_OF_STOCK;
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        pos.createdAt = now;
        pos.updatedAt = now;
        return pos;
    }

    public boolean isFrozen() {
        return frozenByCountId != null;
    }

    public int availableQuantity() {
        int onHand = onHandQuantity == null ? 0 : onHandQuantity;
        int reserved = reservedQuantity == null ? 0 : reservedQuantity;
        return Math.max(0, onHand - reserved);
    }

    public void addOnHand(int quantity) {
        if (quantity < 0) {
            throw new IllegalArgumentException("La quantité d'entrée doit être positive.");
        }
        int current = onHandQuantity == null ? 0 : onHandQuantity;
        this.onHandQuantity = current + quantity;
        this.lastRestockDate = LocalDate.now(ZoneOffset.UTC);
        recomputeStockState();
        touch();
    }

    public void deductOnHand(int quantity) {
        if (quantity < 0) {
            throw new IllegalArgumentException("La quantité de sortie doit être positive.");
        }
        int current = onHandQuantity == null ? 0 : onHandQuantity;
        if (quantity > current) {
            throw new IllegalStateException("Stock physique magasin insuffisant pour l'article " + articleId
                    + " (agence " + agencyId + ") : " + current + " < " + quantity);
        }
        this.onHandQuantity = current - quantity;
        int reserved = reservedQuantity == null ? 0 : reservedQuantity;
        if (reserved > this.onHandQuantity) {
            this.reservedQuantity = this.onHandQuantity;
        }
        this.lastOutAt = LocalDateTime.now(ZoneOffset.UTC);
        recomputeStockState();
        touch();
    }

    public void addInTransit(int quantity) {
        if (quantity < 0) {
            throw new IllegalArgumentException("La quantité en transit doit être positive.");
        }
        this.inTransitQuantity = (inTransitQuantity == null ? 0 : inTransitQuantity) + quantity;
        touch();
    }

    public void deductInTransit(int quantity) {
        if (quantity < 0) {
            throw new IllegalArgumentException("La quantité en transit à déduire doit être positive.");
        }
        int current = inTransitQuantity == null ? 0 : inTransitQuantity;
        this.inTransitQuantity = Math.max(0, current - quantity);
        touch();
    }

    public void addQuarantine(int quantity) {
        if (quantity < 0) {
            throw new IllegalArgumentException("La quantité en quarantaine doit être positive.");
        }
        this.quarantineQuantity = (quarantineQuantity == null ? 0 : quarantineQuantity) + quantity;
        touch();
    }

    public void deductQuarantine(int quantity) {
        if (quantity < 0) {
            throw new IllegalArgumentException("La quantité en quarantaine à déduire doit être positive.");
        }
        int current = quarantineQuantity == null ? 0 : quarantineQuantity;
        this.quarantineQuantity = Math.max(0, current - quantity);
        touch();
    }

    public int reserveAvailableUpTo(int requested) {
        if (requested <= 0) {
            return 0;
        }
        int available = availableQuantity();
        int allocated = Math.min(requested, available);
        int currentReserved = reservedQuantity == null ? 0 : reservedQuantity;
        this.reservedQuantity = currentReserved + allocated;
        recomputeStockState();
        touch();
        return allocated;
    }

    public void releaseReserved(int quantity) {
        if (quantity <= 0) {
            return;
        }
        int current = reservedQuantity == null ? 0 : reservedQuantity;
        this.reservedQuantity = Math.max(0, current - quantity);
        recomputeStockState();
        touch();
    }

    public void recomputeStockState() {
        if (frozenByCountId != null) {
            this.stockState = StockState.FROZEN;
            return;
        }
        int onHand = onHandQuantity == null ? 0 : onHandQuantity;
        int reserved = reservedQuantity == null ? 0 : reservedQuantity;
        int avail = Math.max(0, onHand - reserved);
        Integer effectiveReorder = minQuantity != null ? minQuantity : reorderPoint;
        Integer effectiveMax = maxQuantity != null ? maxQuantity : optimalStockLevel;

        if (onHand <= 0) {
            this.stockState = StockState.OUT_OF_STOCK;
        } else if (avail == 0 && reserved > 0) {
            this.stockState = StockState.RESERVED;
        } else if (effectiveReorder != null && effectiveReorder > 0 && avail <= effectiveReorder) {
            this.stockState = StockState.REORDER;
        } else if (effectiveMax != null && effectiveMax > 0 && onHand > effectiveMax) {
            this.stockState = StockState.OVERSTOCK;
        } else if (lastOutAt != null && lastOutAt.isBefore(LocalDateTime.now(ZoneOffset.UTC).minusDays(90))) {
            this.stockState = StockState.DORMANT;
        } else {
            this.stockState = StockState.NORMAL;
        }
        if (avgDailyOut30d != null && avgDailyOut30d > 0) {
            this.coverageDays = (int) Math.floor(avail / avgDailyOut30d);
        } else {
            this.coverageDays = null;
        }
    }

    public void touch() {
        this.updatedAt = LocalDateTime.now(ZoneOffset.UTC);
        if (this.createdAt == null) {
            this.createdAt = this.updatedAt;
        }
    }
}
