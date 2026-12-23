package com.optimize.elykia.inventory.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "stock_count_line",
        uniqueConstraints = @UniqueConstraint(name = "uq_stock_count_line", columnNames = {"count_id", "article_id"}))
@Getter
@Setter
@NoArgsConstructor
public class StockCountLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "count_id", nullable = false)
    @JsonIgnore
    private StockCount stockCount;

    @Column(name = "article_id", nullable = false)
    private Long articleId;

    @Column(name = "bin_location", length = 64)
    private String binLocation;

    @Column(name = "system_quantity", nullable = false)
    private Integer systemQuantity = 0;

    @Column(name = "first_count_quantity")
    private Integer firstCountQuantity;

    @Column(name = "first_counted_by", length = 100)
    private String firstCountedBy;

    @Column(name = "first_counted_at")
    private LocalDateTime firstCountedAt;

    @Column(name = "second_count_required", nullable = false)
    private Boolean secondCountRequired = false;

    @Column(name = "second_count_quantity")
    private Integer secondCountQuantity;

    @Column(name = "second_counted_by", length = 100)
    private String secondCountedBy;

    @Column(name = "second_counted_at")
    private LocalDateTime secondCountedAt;

    @Column(name = "final_quantity")
    private Integer finalQuantity;

    @Column(name = "discrepancy_quantity")
    private Integer discrepancyQuantity;

    @Column(name = "unit_cost", nullable = false)
    private Double unitCost = 0.0;

    @Column(name = "discrepancy_value", nullable = false)
    private Double discrepancyValue = 0.0;

    @Enumerated(EnumType.STRING)
    @Column(name = "decision", length = 30)
    private StockCountDecision decision;

    @Column(name = "decision_reason", length = 500)
    private String decisionReason;

    @Column(name = "impute_username", length = 100)
    private String imputeUsername;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private StockCountLineStatus status = StockCountLineStatus.PENDING;

    @Column(name = "note", length = 500)
    private String note;

    public void recordCount(int round, int countedQuantity, String actor, String note) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        if (round == 2) {
            this.secondCountQuantity = countedQuantity;
            this.secondCountedBy = actor;
            this.secondCountedAt = now;
            this.finalQuantity = countedQuantity;
            this.status = StockCountLineStatus.RECOUNTED;
        } else {
            this.firstCountQuantity = countedQuantity;
            this.firstCountedBy = actor;
            this.firstCountedAt = now;
            this.finalQuantity = countedQuantity;
            this.status = StockCountLineStatus.COUNTED;
        }
        if (note != null) {
            this.note = note;
        }
        recomputeDiscrepancy();
    }

    public void recomputeDiscrepancy() {
        if (finalQuantity == null) {
            this.discrepancyQuantity = null;
            this.discrepancyValue = 0.0;
            return;
        }
        int sys = systemQuantity != null ? systemQuantity : 0;
        this.discrepancyQuantity = finalQuantity - sys;
        double cost = unitCost != null ? unitCost : 0.0;
        this.discrepancyValue = this.discrepancyQuantity * cost;
    }

    public boolean exceedsTolerance(int toleranceQty, double tolerancePercent, double toleranceAmount) {
        if (discrepancyQuantity == null || discrepancyQuantity == 0) {
            return false;
        }
        int absQty = Math.abs(discrepancyQuantity);
        double absVal = Math.abs(discrepancyValue != null ? discrepancyValue : 0.0);
        int sys = systemQuantity != null ? systemQuantity : 0;
        double pct = sys > 0 ? (absQty * 100.0 / sys) : (absQty > 0 ? 100.0 : 0.0);
        return absQty > toleranceQty || pct > tolerancePercent || absVal > toleranceAmount;
    }
}
