package com.optimize.elykia.tontine.application;

import com.optimize.elykia.commercialstock.api.CommercialStockFacade;
import com.optimize.elykia.commercialstock.api.StockActivityType;
import com.optimize.elykia.inventory.event.ArticlePriceChangedEvent;
import com.optimize.elykia.shared.security.ActingUserSecuritySupport;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * Réaligne le prix de vente des positions continues CREDIT et TONTINE.
 * Le coût d'achat des couches reste inchangé.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class StockPriceRealignmentService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final CommercialStockFacade commercialStockFacade;

    public void realign(ArticlePriceChangedEvent event) {
        if (event == null || event.getArticleId() == null) {
            return;
        }
        String actingUsername = event.getActingUsername() != null ? event.getActingUsername() : "system";
        ActingUserSecuritySupport.runAs(actingUsername, () -> {
            if (event.isCommercialSync()) {
                commercialStockFacade.realignSalePrices(
                        event.getArticleId(), StockActivityType.CREDIT, null,
                        event.getNewCreditSalePrice(), actingUsername);
            }
            if (event.isTontineSync()) {
                commercialStockFacade.realignSalePrices(
                        event.getArticleId(), StockActivityType.TONTINE, null,
                        event.getNewSellingPrice(), actingUsername);
            }
        });
    }

    static String buildComment(String channel, double oldPrice, double newPrice, String actingUsername) {
        return String.format(
                "Action automatique suite à changement de prix %s (ancien: %.0f, nouveau: %.0f) le %s par %s",
                channel,
                oldPrice,
                newPrice,
                LocalDate.now().format(DATE_FMT),
                actingUsername);
    }
}
