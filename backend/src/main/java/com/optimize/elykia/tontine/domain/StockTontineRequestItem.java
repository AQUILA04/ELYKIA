package com.optimize.elykia.tontine.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.optimize.common.entities.entity.Auditable;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.sale.domain.SaleLinePricing;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/**
 * @deprecated Remplacé par {@code com.optimize.elykia.commercialstock.domain.CommercialStockRequestItem}.
 */
@Deprecated(since = "2.16.0", forRemoval = true)
@Entity
@Getter
@Setter
@NoArgsConstructor
public class StockTontineRequestItem extends Auditable<String> {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JsonIgnore
    private StockTontineRequest stockTontineRequest;

    @ManyToOne
    private Articles article;

    private Integer quantity;

    // Prix indicatifs à la création ; prix définitifs figés à la livraison
    @Column(columnDefinition = "double precision default 0")
    private Double unitPrice; // Prix de vente unitaire

    @Column(columnDefinition = "double precision default 0")
    private Double purchasePrice; // Prix d'achat
    
    @Column(columnDefinition = "TEXT")
    private String itemName;

    /**
     * Conditionnement vendu sur les commandes regroupées dans cette ligne.
     * Une demande peut avoir plusieurs lignes du même article (unité, gros, demi-gros, offre).
     */
    @Embedded
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private SaleLinePricing saleLine = new SaleLinePricing();

    @OneToMany(mappedBy = "requestItem", cascade = CascadeType.ALL, orphanRemoval = true)
    @JsonIgnore
    private List<StockTontineRequestItemSource> sources = new ArrayList<>();

    public void addSource(StockTontineRequestItemSource source) {
        sources.add(source);
        source.setRequestItem(this);
    }
}
