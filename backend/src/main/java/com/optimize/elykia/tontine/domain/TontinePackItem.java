package com.optimize.elykia.tontine.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * Ligne d'article d'un pack tontine prédéfini (RG-01, RG-02, RG-36 à RG-38).
 */
@Entity
@Table(name = "tontine_pack_item", uniqueConstraints = {
        @UniqueConstraint(name = "uq_tontine_pack_item_article", columnNames = {"pack_id", "article_id"})
})
@Getter
@Setter
public class TontinePackItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pack_id", nullable = false)
    private TontinePack pack;

    @Column(name = "article_id", nullable = false)
    private Long articleId;

    @Column(name = "article_name", nullable = false, length = 255)
    private String articleName;

    @Column(name = "sale_pack_mode", nullable = false, length = 30)
    private String salePackMode = "UNIT";

    @Column(name = "pack_label", length = 120)
    private String packLabel;

    @Column(name = "units_per_pack", nullable = false)
    private int unitsPerPack = 1;

    @Column(name = "quantity", nullable = false)
    private int quantity = 1;

    @Column(name = "tontine_unit_price", nullable = false, precision = 19, scale = 2)
    private BigDecimal tontineUnitPrice = TontineMoney.ZERO;

    @Column(name = "retail_line_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal retailLineAmount = TontineMoney.ZERO;

    @Column(name = "allocated_line_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal allocatedLineAmount = TontineMoney.ZERO;

    @Column(name = "estimated_unit_cost", nullable = false, precision = 19, scale = 2)
    private BigDecimal estimatedUnitCost = TontineMoney.ZERO;
}
