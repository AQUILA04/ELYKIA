package com.optimize.elykia.inventory.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "stock_adjustment_line")
@Getter
@Setter
@NoArgsConstructor
public class StockAdjustmentLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "adjustment_id", nullable = false)
    @JsonIgnore
    private StockAdjustment adjustment;

    @Column(name = "article_id", nullable = false)
    private Long articleId;

    @Column(name = "quantity_delta", nullable = false)
    private Integer quantityDelta = 0;

    @Column(name = "unit_cost", nullable = false)
    private Double unitCost = 0.0;

    @Column(name = "total_cost", nullable = false)
    private Double totalCost = 0.0;

    @Column(name = "impute_username", length = 100)
    private String imputeUsername;

    @Column(name = "notes", length = 500)
    private String notes;
}
