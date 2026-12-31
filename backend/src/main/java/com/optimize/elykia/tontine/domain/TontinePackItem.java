package com.optimize.elykia.tontine.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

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

    /** Libellé métier du poste (« Riz »). {@code article_id} reste l'article par défaut. */
    @Column(name = "slot_label", length = 255)
    private String slotLabel;

    @Column(name = "default_article_id")
    private Long defaultArticleId;

    /** Articles au choix figés avec l'offre, défaut compris (ordre 0), au même prix tontine. */
    @OneToMany(mappedBy = "item", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @OrderBy("sortOrder ASC, id ASC")
    private List<TontinePackItemVariant> variants = new ArrayList<>();

    public String getSlotLabel() {
        return StringUtils.hasText(slotLabel) ? slotLabel : articleName;
    }

    public Long getDefaultArticleId() {
        return defaultArticleId != null ? defaultArticleId : articleId;
    }

    /** Vrai quand le poste propose au moins deux articles. */
    public boolean isCustomizable() {
        return variants != null && variants.size() > 1;
    }
}
