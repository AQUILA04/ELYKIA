package com.optimize.elykia.sale.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.optimize.common.entities.entity.Auditable;
import com.optimize.common.entities.exception.ApplicationException;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.inventory.web.dto.StockEntryDto;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.domain.SalePackMode;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Entity
@Getter
@Setter
@NoArgsConstructor
public class CreditArticles extends Auditable<String> {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne
    @JsonIgnore
    private Credit credit;
    @ManyToOne
    private Articles articles;
    private Integer quantity;
    @Column(columnDefinition = "double precision default 0")
    @Setter(AccessLevel.NONE)
    private Double unitPrice;
    @Column(columnDefinition = "double precision default 0")
    private Double unitPurchaseCost;
    private Long stockItemId;

    private Long tontineItemId;

    @Column(name = "substituted_from_article_id")
    private Long substitutedFromArticleId;

    /** Remise caisse de la ligne (brut − net), accordée avec la permission de remise caisse. Null hors caisse. */
    @Column(name = "discount_amount")
    private Double discountAmount;

    /** Motif obligatoire de la remise caisse. */
    @Column(name = "discount_reason", length = 200)
    private String discountReason;

    /** Utilisateur qui a accordé la remise caisse. */
    @Column(name = "discount_by", length = 120)
    private String discountBy;

    @Embedded
    @com.fasterxml.jackson.annotation.JsonUnwrapped
    private SaleLinePricing saleLine = new SaleLinePricing();

    @Transient
    @com.fasterxml.jackson.annotation.JsonIgnore
    private SalePackMode requestedSalePackMode;

    @Transient
    @com.fasterxml.jackson.annotation.JsonIgnore
    private Integer requestedPackCount;

    @Transient
    @com.fasterxml.jackson.annotation.JsonIgnore
    private Integer requestedUnitsPerPack;

    @Transient
    private Double persistedUnitPrice;

    public void setUnitPrice(Double unitPrice) {
        if (!Objects.equals(this.unitPrice, unitPrice)) {
            CreditArticleUnitPricePolicy.assertUnitPriceMutable(this);
            // Prix accepté tant que la vente n'est pas figée (valorisation au stock pendant la distribution) :
            // il devient la référence contrôlée par preventFrozenUnitPriceChange une fois la vente en cours.
            this.persistedUnitPrice = unitPrice;
        }
        this.unitPrice = unitPrice;
    }

    @PostLoad
    @PostPersist
    private void rememberUnitPrice() {
        this.persistedUnitPrice = this.unitPrice;
    }

    @PreUpdate
    private void preventFrozenUnitPriceChange() {
        if (getCredit() != null && CreditArticleUnitPricePolicy.isUnitPriceFrozen(getCredit().getStatus())) {
            if (!Objects.equals(unitPrice, persistedUnitPrice)) {
                throw new CustomValidationException(
                        "Le prix unitaire est figé pour une vente en cours ou clôturée et ne peut plus être modifié.");
            }
        }
    }

    public CreditArticles(Long articleId, Integer quantity) {
        articles = new Articles(articleId);
        this.quantity = quantity;
    }

    public Long getArticlesId() {
        if(Objects.nonNull(articles)) {
            return articles.getId();
        }
        return null;
    }

    public Long getCreditId() {
        if (Objects.nonNull(credit)) {
            return credit.getId();
        }
        return null;
    }

    public Double getTotalPrice() {
        if (saleLine != null && saleLine.getLineAmount() != null && saleLine.getLineAmount() > 0) {
            return saleLine.getLineAmount();
        }
        if (unitPrice == null || quantity == null) {
            return 0d;
        }
        return unitPrice * quantity;
    }

    public void returnQuantity (Integer quantity) {
        this.quantity -= quantity;
    }

    public static Set<CreditArticles> from (StockEntryDto entry) {
        return entry.getArticleEntries()
                .stream()
                .map(ae -> {
                    CreditArticles line = new CreditArticles(ae.getArticleId(), ae.getQuantity());
                    line.setSubstitutedFromArticleId(ae.getSubstitutedFromArticleId());
                    return line;
                }).collect(Collectors.toSet());
    }
}
