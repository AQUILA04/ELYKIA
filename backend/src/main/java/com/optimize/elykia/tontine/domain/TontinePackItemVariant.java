package com.optimize.elykia.tontine.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** Article au choix d'un poste d'offre d'édition, figé à la création de l'offre. */
@Entity
@Table(name = "tontine_pack_item_variant", uniqueConstraints = {
        @UniqueConstraint(name = "uq_tontine_pack_item_variant", columnNames = {"tontine_pack_item_id", "article_id"})
})
@Getter
@Setter
public class TontinePackItemVariant {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tontine_pack_item_id", nullable = false)
    private TontinePackItem item;

    @Column(name = "article_id", nullable = false)
    private Long articleId;

    @Column(name = "article_name", nullable = false, length = 255)
    private String articleName;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "tontine_unit_price", nullable = false, precision = 19, scale = 2)
    private BigDecimal tontineUnitPrice = TontineMoney.ZERO;
}
