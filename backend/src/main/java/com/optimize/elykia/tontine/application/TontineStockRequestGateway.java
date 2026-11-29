package com.optimize.elykia.tontine.application;

import com.optimize.elykia.commercialstock.api.LegacyStockRequestGateway;
import com.optimize.elykia.commercialstock.api.StockActivityType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Validation et livraison des demandes tontine depuis l'écran de préparation v2, par le flux historique. */
@Component
@RequiredArgsConstructor
public class TontineStockRequestGateway implements LegacyStockRequestGateway {

    private final StockTontineRequestService stockTontineRequestService;

    @Override
    public StockActivityType activityType() {
        return StockActivityType.TONTINE;
    }

    @Override
    public void validate(Long legacyRequestId) {
        stockTontineRequestService.validate(legacyRequestId);
    }

    @Override
    public void deliver(Long legacyRequestId) {
        stockTontineRequestService.deliver(legacyRequestId);
    }
}
