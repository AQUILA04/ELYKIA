package com.optimize.elykia.sale.application;

import com.optimize.elykia.commercialstock.api.LegacyStockReturnGateway;
import com.optimize.elykia.commercialstock.api.StockActivityType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;

/** Validation et refus des retours crédit depuis l'écran de contrôle v2, par le flux historique. */
@Component
@RequiredArgsConstructor
public class CreditStockReturnGateway implements LegacyStockReturnGateway {

    private final StockReturnService service;

    @Override
    public StockActivityType activityType() {
        return StockActivityType.CREDIT;
    }

    @Override
    public void validate(Long legacyReturnId, Map<Long, Integer> warehouseQuantities) {
        service.validateReturn(legacyReturnId, warehouseQuantities);
    }

    @Override
    public void refuse(Long legacyReturnId) {
        service.refuseReturn(legacyReturnId);
    }
}
