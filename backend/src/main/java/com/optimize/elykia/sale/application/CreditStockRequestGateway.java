package com.optimize.elykia.sale.application;

import com.optimize.elykia.commercialstock.api.LegacyStockRequestGateway;
import com.optimize.elykia.commercialstock.api.StockActivityType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Validation et livraison des demandes crédit depuis l'écran de préparation v2, par le flux historique. */
@Component
@RequiredArgsConstructor
public class CreditStockRequestGateway implements LegacyStockRequestGateway {

    private final StockRequestService stockRequestService;

    @Override
    public StockActivityType activityType() {
        return StockActivityType.CREDIT;
    }

    @Override
    public void validate(Long legacyRequestId) {
        stockRequestService.validateRequest(legacyRequestId);
    }

    @Override
    public void deliver(Long legacyRequestId) {
        stockRequestService.deliverRequest(legacyRequestId);
    }
}
