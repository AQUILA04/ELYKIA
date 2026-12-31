package com.optimize.elykia.tontine.domain;

import java.math.BigDecimal;
import com.fasterxml.jackson.annotation.JsonBackReference;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.sale.domain.SaleLinePricing;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(name = "tontine_delivery_item")
public class TontineDeliveryItem {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @ManyToOne
    @JoinColumn(name = "delivery_id", nullable = false)
    @JsonBackReference
    private TontineDelivery delivery;

    @ManyToOne(optional = false)
    @JoinColumn(name = "article_id")
    private Articles articles;

    @Deprecated
    @Column(name = "article_id", updatable = false, insertable = false)
    private Long articleId;
    
    @Deprecated
    @Column(name = "article_name", nullable = false, columnDefinition = "TEXT")
    private String articleName;
    
    @Deprecated
    @Column(name = "article_code")
    private String articleCode;
    
    @Column(name = "quantity", nullable = false)
    private Integer quantity;
    
    @Column(name = "unit_price", nullable = false, precision = 19, scale = 2)
    private BigDecimal unitPrice;
    
    @Column(name = "total_price", nullable = false, precision = 19, scale = 2)
    private BigDecimal totalPrice;

    @Column(name = "tontine_pack_item_id")
    private Long tontinePackItemId;

    @Column(name = "substituted_from_article_id")
    private Long substitutedFromArticleId;

    /** Commande de pack : faux quand l'article vient d'une personnalisation du membre. Nul hors pack. */
    @Column(name = "chosen_from_default")
    private Boolean chosenFromDefault;

    @Column(name = "allocated_line_amount", precision = 19, scale = 2)
    private BigDecimal allocatedLineAmount;

    @Embedded
    private SaleLinePricing saleLine = new SaleLinePricing();
}
