package com.optimize.elykia.tontine.application;

import com.optimize.elykia.inventory.domain.SalePackMode;
import com.optimize.elykia.sale.web.dto.SaleLineQuote;
import com.optimize.elykia.tontine.domain.TontineArticlePrice;
import com.optimize.elykia.tontine.domain.TontineMoney;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineArticlePriceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * Prix tontine distinct du crédit (plan §5.5, décision q. 9) : quand la grille tontine contient l'article
 * (prix de l'agence de la session, sinon prix commun), il remplace le prix de vente du devis. Le coût
 * (couche FIFO du stock du commercial) n'est pas touché ; la marge est recalculée.
 */
@Service
@Transactional(readOnly = true)
public class TontinePriceGridService {

    private final TontineArticlePriceRepository repository;

    public TontinePriceGridService(TontineArticlePriceRepository repository) {
        this.repository = repository;
    }

    public Optional<TontineArticlePrice> findPrice(Long articleId, Long agencyId) {
        if (articleId == null) {
            return Optional.empty();
        }
        if (agencyId != null) {
            Optional<TontineArticlePrice> agencyPrice =
                    repository.findFirstByArticleIdAndAgencyIdAndActiveTrueOrderByUpdatedAtDesc(articleId, agencyId);
            if (agencyPrice.isPresent()) {
                return agencyPrice;
            }
        }
        return repository.findFirstByArticleIdAndAgencyIdIsNullAndActiveTrueOrderByUpdatedAtDesc(articleId);
    }

    /**
     * Grille applicable à l'agence : prix d'agence s'il existe, sinon prix commun.
     * Une ligne d'une autre agence n'est jamais renvoyée.
     */
    public java.util.List<TontineArticlePrice> listApplicablePrices(Long agencyId) {
        java.util.Map<Long, TontineArticlePrice> byArticle = new java.util.LinkedHashMap<>();
        for (TontineArticlePrice price : repository.findByActiveTrueOrderByArticleIdAsc()) {
            if (price.getArticleId() == null) {
                continue;
            }
            boolean agencyMatch = agencyId != null && agencyId.equals(price.getAgencyId());
            boolean global = price.getAgencyId() == null;
            if (!agencyMatch && !global) {
                continue;
            }
            TontineArticlePrice current = byArticle.get(price.getArticleId());
            if (current == null || (agencyMatch && current.getAgencyId() == null)) {
                byArticle.put(price.getArticleId(), price);
            }
        }
        return java.util.List.copyOf(byArticle.values());
    }

    /** Applique la grille au devis ; sans prix tontine actif pour l'article, le devis est rendu tel quel. */
    public SaleLineQuote apply(SaleLineQuote quote, Long articleId, Long agencyId) {
        if (quote == null) {
            return null;
        }
        return findPrice(articleId, agencyId)
                .filter(price -> TontineMoney.isPositive(price.getUnitPrice()))
                .map(price -> reprice(quote, price))
                .orElse(quote);
    }

    static SaleLineQuote reprice(SaleLineQuote quote, TontineArticlePrice price) {
        SalePackMode mode = quote.getMode() == null ? SalePackMode.UNIT : quote.getMode();
        int count;
        BigDecimal packPrice;
        if (mode == SalePackMode.UNIT) {
            count = quote.getUnitQuantity();
            packPrice = TontineMoney.of(price.getUnitPrice());
        } else {
            int perPack = quote.getUnitsPerPack() != null && quote.getUnitsPerPack() > 0 ? quote.getUnitsPerPack() : 1;
            count = quote.getPackCount() != null ? quote.getPackCount() : quote.getUnitQuantity() / perPack;
            boolean gridPack = mode.name().equals(price.getPackMode()) && TontineMoney.isPositive(price.getPackPrice());
            packPrice = gridPack
                    ? TontineMoney.of(price.getPackPrice())
                    : TontineMoney.multiply(price.getUnitPrice(), perPack);
        }
        BigDecimal lineAmount = TontineMoney.multiply(packPrice, count);
        BigDecimal cost = TontineMoney.of(quote.getLinePurchaseAmount());
        return SaleLineQuote.builder()
                .mode(quote.getMode())
                .label(quote.getLabel())
                .unitQuantity(quote.getUnitQuantity())
                .packCount(quote.getPackCount())
                .unitsPerPack(quote.getUnitsPerPack())
                .packPrice(packPrice.doubleValue())
                .lineAmount(lineAmount.doubleValue())
                .linePurchaseAmount(cost.doubleValue())
                .lineMargin(TontineMoney.subtract(lineAmount, cost).doubleValue())
                .build();
    }
}
