package com.optimize.elykia.inventory.application;

import com.optimize.elykia.inventory.web.dto.FifoConsumptionResult;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.domain.ArticleStockLot;
import com.optimize.elykia.inventory.domain.StockReceptionItem;
import com.optimize.elykia.inventory.domain.ArticleStockLotMovementType;
import com.optimize.elykia.inventory.domain.ArticleStockLotSourceType;
import jakarta.annotation.Nullable;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * Comportement historique : pas de lots, valorisation via purchasePrice catalogue.
 */
@Component
public class LegacyStockValuationAdapter {

    /**
     * Mode legacy : aucun lot n'est créé. Les entrées magasin restent gérées via {@code Articles.stockQuantity}
     * et {@code Articles.purchasePrice} (voir {@link com.optimize.elykia.inventory.application.ArticlesService}).
     *
     * @return {@code null} — absence volontaire de lot ; les appelants ne doivent pas déréférencer le retour.
     */
    public ArticleStockLot registerEntry(
            Articles article,
            int quantity,
            double unitPurchasePrice,
            ArticleStockLotSourceType sourceType,
            StockReceptionItem receptionItem,
            LocalDate entryDate) {
        return null;
    }

    public void cancelEntry(StockReceptionItem receptionItem) {
        // En mode legacy, il n'y a pas de lot à annuler côté valorisation.
        // La quantité de stock est déjà gérée par StockReceptionService.
    }

    public FifoConsumptionResult consume(
            Articles article,
            int quantity,
            ArticleStockLotMovementType movementType,
            String sourceType,
            Long sourceId) {
        double unitCost = article.getPurchasePrice();
        double totalCost = unitCost * quantity;
        return FifoConsumptionResult.builder()
                .totalCost(totalCost)
                .averageUnitCost(unitCost)
                .quantityConsumed(quantity)
                .build();
    }

    private com.optimize.elykia.inventory.api.WarehouseStockPort warehouseStockPort;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setWarehouseStockPort(
            @org.springframework.context.annotation.Lazy com.optimize.elykia.inventory.api.WarehouseStockPort warehouseStockPort) {
        this.warehouseStockPort = warehouseStockPort;
    }

    public double getStockValuation(Articles article) {
        int qty = resolveOnHand(article);
        return qty * article.getPurchasePrice();
    }

    public double getEstimatedMargin(Articles article, double salePrice) {
        int qty = resolveOnHand(article);
        return qty * (salePrice - article.getPurchasePrice());
    }

    private int resolveOnHand(Articles article) {
        if (article == null || article.getId() == null || warehouseStockPort == null) {
            return 0;
        }
        return warehouseStockPort.getTotalOnHandAcrossAgencies(article.getId());
    }

    public double resolveEntryUnitPrice(Articles article, Double requestedUnitPrice) {
        if (requestedUnitPrice != null && requestedUnitPrice > 0) {
            return requestedUnitPrice;
        }
        return article.getPurchasePrice();
    }
}
