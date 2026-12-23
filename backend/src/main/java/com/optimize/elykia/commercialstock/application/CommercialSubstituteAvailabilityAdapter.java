package com.optimize.elykia.commercialstock.application;

import com.optimize.elykia.commercialstock.api.CommercialStockFacade;
import com.optimize.elykia.commercialstock.api.StockActivityType;
import com.optimize.elykia.inventory.spi.CommercialSubstituteAvailabilityPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
@RequiredArgsConstructor
public class CommercialSubstituteAvailabilityAdapter implements CommercialSubstituteAvailabilityPort {

    private final CommercialStockFacade commercialStockFacade;

    @Override
    public int availableForSale(String commercialUsername, Long articleId, String activityType) {
        if (!StringUtils.hasText(commercialUsername) || articleId == null) {
            return 0;
        }
        StockActivityType activity = "TONTINE".equalsIgnoreCase(activityType)
                ? StockActivityType.TONTINE
                : StockActivityType.CREDIT;
        return Math.max(0, commercialStockFacade.availableForSale(commercialUsername.trim(), articleId, activity));
    }
}
