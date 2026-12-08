package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.commercialstock.api.CommercialSalePriceSource;
import com.optimize.elykia.commercialstock.api.CommercialStockConsumptionResult;
import com.optimize.elykia.commercialstock.api.CommercialStockFacade;
import com.optimize.elykia.commercialstock.api.CommercialStockMovementType;
import com.optimize.elykia.commercialstock.api.CommercialStockReferenceType;
import com.optimize.elykia.commercialstock.api.ConsumeStockCommand;
import com.optimize.elykia.commercialstock.api.StockActivityType;
import com.optimize.elykia.sale.domain.CreditArticles;
import com.optimize.elykia.tontine.domain.TontineDelivery;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Lot 2 : passerelle unique entre la remise tontine et le stock commercial continu ({@code commercialstock},
 * activité {@code TONTINE}). Consomme les couches FIFO dans la transaction de la remise et renvoie le coût
 * d'achat réel de couche (plus aucune lecture du prix d'achat catalogue ni écriture sur {@code TontineStock}).
 */
@Service
public class CommercialStockTontineGateway {

    private final CommercialStockFacade facade;

    public CommercialStockTontineGateway(CommercialStockFacade facade) {
        this.facade = facade;
    }

    /** Vérifie avant toute écriture que le stock commercial continu (TONTINE) couvre la totalité de la remise (K9). */
    public void assertAvailability(Collection<CreditArticles> lines, String commercial) {
        if (commercial == null || commercial.isBlank()) {
            throw new CustomValidationException("Le commercial de la remise tontine est obligatoire.");
        }
        if (lines == null || lines.isEmpty()) {
            throw new CustomValidationException("La remise tontine doit contenir au moins un article.");
        }
        Map<Long, Integer> neededByArticle = new HashMap<>();
        Map<Long, String> namesByArticle = new HashMap<>();
        for (CreditArticles line : lines) {
            Long articleId = line.getArticlesId();
            if (articleId == null || line.getQuantity() == null || line.getQuantity() <= 0) {
                throw new CustomValidationException("Ligne d'article invalide pour la remise tontine.");
            }
            neededByArticle.merge(articleId, line.getQuantity(), Integer::sum);
            String name = line.getArticles() != null && line.getArticles().getCommercialName() != null
                    ? line.getArticles().getCommercialName()
                    : "Article #" + articleId;
            namesByArticle.putIfAbsent(articleId, name);
        }

        List<String> shortages = new ArrayList<>();
        for (Map.Entry<Long, Integer> entry : neededByArticle.entrySet()) {
            Long articleId = entry.getKey();
            int needed = entry.getValue();
            int onHand = facade.availableQuantity(commercial, articleId, StockActivityType.TONTINE);
            int reserved = facade.reservedForPendingReturns(commercial, articleId, StockActivityType.TONTINE);
            int sellable = Math.max(0, onHand - reserved);
            if (sellable < needed) {
                String name = namesByArticle.get(articleId);
                if (reserved > 0 && onHand >= needed) {
                    shortages.add(String.format("%s (%d en main dont %d réservé(s) par un retour en attente, %d demandé(s))",
                            name, onHand, reserved, needed));
                } else {
                    shortages.add(String.format("%s (%d disponible(s), %d demandé(s))", name, sellable, needed));
                }
            }
        }
        if (!shortages.isEmpty()) {
            throw new CustomValidationException(
                    "Stock tontine insuffisant chez le commercial : " + String.join(" ; ", shortages)
                            + " — demandez la sortie du stock avant la remise.");
        }
    }

    /**
     * Consomme le stock continu (activité {@code TONTINE}) pour chaque ligne de la remise dans la transaction
     * courante, met à jour le coût d'achat FIFO et la marge sur chaque ligne, et renvoie le coût d'achat FIFO total.
     */
    public double consumeForDelivery(
            Collection<CreditArticles> lines,
            String commercial,
            Long creditId,
            String creditReference,
            TontineDelivery delivery,
            LocalDate accountingDate,
            String performedBy) {
        Long sessionId = delivery != null
                && delivery.getTontineMember() != null
                && delivery.getTontineMember().getTontineSession() != null
                ? delivery.getTontineMember().getTontineSession().getId()
                : null;
        double totalFifoPurchaseCost = 0.0;

        for (CreditArticles line : lines) {
            Long articleId = line.getArticlesId();
            int qty = line.getQuantity();
            String articleName = line.getArticles() != null && line.getArticles().getCommercialName() != null
                    ? line.getArticles().getCommercialName()
                    : "Article #" + articleId;

            CommercialStockConsumptionResult result;
            try {
                result = facade.consume(new ConsumeStockCommand(
                        commercial,
                        articleId,
                        StockActivityType.TONTINE,
                        CommercialStockMovementType.TONTINE_DELIVERY,
                        qty,
                        CommercialSalePriceSource.CURRENT_CATALOG,
                        line.getUnitPrice(),
                        CommercialStockReferenceType.CREDIT,
                        creditId,
                        creditReference,
                        sessionId,
                        accountingDate,
                        null,
                        performedBy != null ? performedBy : commercial));
            } catch (CustomValidationException ex) {
                throw ex;
            } catch (RuntimeException ex) {
                throw new CustomValidationException(articleName + " : " + ex.getMessage());
            }

            double linePurchaseCost = result.totalPurchaseValue();
            totalFifoPurchaseCost += linePurchaseCost;

            if (line.getSaleLine() != null) {
                double lineAmount = line.getSaleLine().getLineAmount() != null
                        ? line.getSaleLine().getLineAmount()
                        : (line.getUnitPrice() != null ? line.getUnitPrice() * qty : 0.0);
                line.getSaleLine().setLinePurchaseAmount(linePurchaseCost);
                line.getSaleLine().setLineMargin(lineAmount - linePurchaseCost);
            }
        }
        return totalFifoPurchaseCost;
    }
}
