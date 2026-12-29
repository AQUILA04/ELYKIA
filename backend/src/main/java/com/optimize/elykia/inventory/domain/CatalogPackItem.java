package com.optimize.elykia.inventory.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "catalog_pack_item", uniqueConstraints = {
        @UniqueConstraint(name = "uq_catalog_pack_item_article", columnNames = {"version_id", "article_id"})
})
@Getter
@Setter
public class CatalogPackItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "version_id", nullable = false)
    private CatalogPackVersion version;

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
}
