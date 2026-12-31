package com.optimize.elykia.inventory.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** Article proposé au choix sur un poste de pack catalogue, au même prix que le défaut. */
@Entity
@Table(name = "catalog_pack_item_variant", uniqueConstraints = {
        @UniqueConstraint(name = "uq_catalog_pack_item_variant", columnNames = {"catalog_pack_item_id", "article_id"})
})
@Getter
@Setter
public class CatalogPackItemVariant {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "catalog_pack_item_id", nullable = false)
    private CatalogPackItem item;

    @Column(name = "article_id", nullable = false)
    private Long articleId;

    @Column(name = "article_name", nullable = false, length = 255)
    private String articleName;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;
}
