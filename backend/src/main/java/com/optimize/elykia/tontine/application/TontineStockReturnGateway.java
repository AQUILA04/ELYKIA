package com.optimize.elykia.tontine.application;

import com.optimize.elykia.commercialstock.api.LegacyStockReturnGateway;
import com.optimize.elykia.commercialstock.api.StockActivityType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;

/** Validation et refus des retours tontine depuis l'écran de contrôle v2, par le flux historique. */
@Component
@RequiredArgsConstructor
public class TontineStockReturnGateway implements LegacyStockReturnGateway {

    private final StockTontineReturnService service;

    @Override
    public StockActivityType activityType() {
        return StockActivityType.TONTINE;
    }

    @Override
    public void validate(Long legacyReturnId, Map<Long, Integer> warehouseQuantities) {
        service.validate(legacyReturnId, warehouseQuantities);
    }

    @Override
    public void refuse(Long legacyReturnId) {
        service.refuseReturn(legacyReturnId);
    }
}
