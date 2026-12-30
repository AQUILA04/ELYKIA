package com.optimize.elykia.tontine.application;

import com.optimize.elykia.inventory.api.PackTontineReferencePrice;
import com.optimize.elykia.inventory.domain.Articles;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
public class TontinePackReferencePrice implements PackTontineReferencePrice {

    private final TontinePackCatalogService packService;

    public TontinePackReferencePrice(TontinePackCatalogService packService) {
        this.packService = packService;
    }

    @Override
    public BigDecimal unitPrice(Articles article, Long agencyId) {
        return packService.resolveTontineUnitPrice(article, agencyId);
    }
}
