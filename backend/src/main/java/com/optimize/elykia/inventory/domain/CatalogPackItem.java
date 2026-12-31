package com.optimize.elykia.inventory.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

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

    /** Libellé métier du poste (« Riz »). {@code article_id} reste l'article par défaut. */
    @Column(name = "slot_label", length = 255)
    private String slotLabel;

    @Column(name = "default_article_id")
    private Long defaultArticleId;

    /** Articles au choix, défaut compris (ordre 0). */
    @OneToMany(mappedBy = "item", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @OrderBy("sortOrder ASC, id ASC")
    private List<CatalogPackItemVariant> variants = new ArrayList<>();

    public String getSlotLabel() {
        return StringUtils.hasText(slotLabel) ? slotLabel : articleName;
    }

    public Long getDefaultArticleId() {
        return defaultArticleId != null ? defaultArticleId : articleId;
    }
}
