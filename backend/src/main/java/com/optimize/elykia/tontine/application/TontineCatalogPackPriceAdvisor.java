package com.optimize.elykia.tontine.application;

import com.optimize.elykia.inventory.api.CatalogPackPriceAdvisor;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
@RequiredArgsConstructor
class TontineCatalogPackPriceAdvisor implements CatalogPackPriceAdvisor {

    private final ArticlesRepository articlesRepository;
    private final ObjectProvider<TontinePackCatalogService> packService;

    @Override
    public BigDecimal tontineUnitPrice(Long articleId) {
        return articlesRepository.findById(articleId)
                .map(article -> packService.getObject().resolveTontineUnitPrice(article,
                        TontinePackCatalogService.comparisonAgency(null)))
                .orElse(null);
    }
}
