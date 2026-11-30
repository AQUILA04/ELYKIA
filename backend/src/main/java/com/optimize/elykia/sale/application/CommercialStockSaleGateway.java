package com.optimize.elykia.sale.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.service.ParameterService;
import com.optimize.elykia.commercialstock.api.CommercialSalePriceSource;
import com.optimize.elykia.commercialstock.api.CommercialStockConsumptionResult;
import com.optimize.elykia.commercialstock.api.CommercialStockFacade;
import com.optimize.elykia.commercialstock.api.CommercialStockMovementType;
import com.optimize.elykia.commercialstock.api.CommercialStockReferenceType;
import com.optimize.elykia.commercialstock.api.ConsumeStockCommand;
import com.optimize.elykia.commercialstock.api.StockActivityType;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

/**
 * Sorties et restitutions de stock commercial pour la vente.
 * Le stock continu est la source écrite. Le miroir legacy n'est pas rejoué.
 */
@Service
public class CommercialStockSaleGateway {

    public static final String PRICE_SOURCE_KEY = "CREDIT_SALE_PRICE_SOURCE";

    private final CommercialStockFacade facade;
    private final ParameterService parameterService;

    public CommercialStockSaleGateway(CommercialStockFacade facade, ParameterService parameterService) {
        this.facade = facade;
        this.parameterService = parameterService;
    }

    public CommercialSalePriceSource currentPriceSource() {
        return CommercialSalePriceSource.fromParameter(
                parameterService.getValue(PRICE_SOURCE_KEY), CommercialSalePriceSource.LAYER_FIFO);
    }

    public CommercialStockConsumptionResult sell(String collector, Long articleId, String articleName, int quantity,
                                                 Double catalogPrice, Long creditId, String reference,
                                                 LocalDate accountingDate, String backdatedReason, String performedBy) {
        requireLine(collector, articleId, quantity, articleName);
        if (backdatedReason == null || backdatedReason.isBlank()) {
            assertSellable(collector, articleId, quantity, articleName);
        }
        try {
            CommercialStockConsumptionResult result = facade.consume(new ConsumeStockCommand(
                    collector,
                    articleId,
                    StockActivityType.CREDIT,
                    CommercialStockMovementType.CREDIT_SALE,
                    quantity,
                    currentPriceSource(),
                    catalogPrice,
                    CommercialStockReferenceType.CREDIT,
                    creditId,
                    reference,
                    null,
                    accountingDate,
                    blankToNull(backdatedReason),
                    performedBy));
            if (result.averageSalePrice() <= 0) {
                throw new CustomValidationException(
                        "Prix de vente indisponible dans le stock du commercial pour l'article : " + articleName);
            }
            return result;
        } catch (CustomValidationException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new CustomValidationException(articleName + " : " + ex.getMessage());
        }
    }

    public CommercialStockConsumptionResult returnToWarehouse(String collector, Long articleId, String articleName,
                                                              int quantity, Long returnId, LocalDate accountingDate,
                                                              String backdatedReason, String performedBy) {
        requireLine(collector, articleId, quantity, articleName);
        if (backdatedReason == null || backdatedReason.isBlank()) {
            assertAvailable(collector, articleId, quantity, articleName);
        }
        return facade.consume(new ConsumeStockCommand(
                collector,
                articleId,
                StockActivityType.CREDIT,
                CommercialStockMovementType.RETURN,
                quantity,
                CommercialSalePriceSource.LAYER_FIFO,
                null,
                CommercialStockReferenceType.STOCK_RETURN,
                returnId,
                null,
                null,
                accountingDate,
                blankToNull(backdatedReason),
                performedBy));
    }

    public void restoreSale(String collector, Long articleId, String articleName, int quantity, Long creditId,
                            LocalDate accountingDate, String performedBy) {
        requireLine(collector, articleId, quantity, articleName);
        int restored = facade.restoreByReference(
                collector,
                articleId,
                StockActivityType.CREDIT,
                CommercialStockReferenceType.CREDIT,
                creditId,
                CommercialStockMovementType.SALE_CANCELLATION,
                quantity,
                accountingDate,
                performedBy);
        if (restored != quantity) {
            throw new CustomValidationException(
                    "Impossible de restituer " + quantity + " x " + articleName
                            + " dans le stock du commercial (restitué : " + restored + ").");
        }
    }

    /**
     * Les articles d'une demande de retour pas encore validée sont réservés : pour les vendre, le commercial annule
     * d'abord sa demande. Une vente sur des articles manquants est refusée (« stock manquant »).
     */
    private void assertSellable(String collector, Long articleId, int quantity, String articleName) {
        int onHand = facade.availableQuantity(collector, articleId, StockActivityType.CREDIT);
        int reserved = facade.reservedForPendingReturns(collector, articleId, StockActivityType.CREDIT);
        if (onHand - reserved >= quantity) {
            return;
        }
        if (reserved > 0 && onHand >= quantity) {
            throw new CustomValidationException(String.format(
                    "Stock manquant pour %s : %d en main dont %d réservé(s) par une demande de retour en attente. "
                            + "Annulez la demande de retour pour vendre ces articles.", articleName, onHand, reserved));
        }
        throw new CustomValidationException(String.format(
                "Stock manquant pour %s : %d disponible(s), %d demandé(s).", articleName, Math.max(0, onHand - reserved), quantity));
    }

    private void assertAvailable(String collector, Long articleId, int quantity, String articleName) {
        int available = facade.availableQuantity(collector, articleId, StockActivityType.CREDIT);
        if (available < quantity) {
            throw new CustomValidationException(
                    "Stock insuffisant chez le commercial pour l'article : " + articleName);
        }
    }

    private static void requireLine(String collector, Long articleId, int quantity, String articleName) {
        if (collector == null || collector.isBlank() || articleId == null || quantity <= 0) {
            throw new CustomValidationException(
                    "Ligne de stock commercial invalide pour l'article : " + articleName);
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
