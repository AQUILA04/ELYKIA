package com.optimize.elykia.tontine.application;

import com.optimize.elykia.inventory.api.CatalogPackOfferUsage;
import com.optimize.elykia.tontine.infrastructure.persistence.TontinePackRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class TontineCatalogPackOfferUsage implements CatalogPackOfferUsage {

    private final TontinePackRepository packRepository;

    @Override
    public boolean isUsed(Long catalogPackId) {
        return catalogPackId != null && packRepository.existsByCatalogPackId(catalogPackId);
    }

    @Override
    public boolean isVersionUsed(Long catalogPackVersionId) {
        return catalogPackVersionId != null && packRepository.existsByCatalogPackVersionId(catalogPackVersionId);
    }

    @Override
    public long countOffers(Long catalogPackId) {
        return catalogPackId == null ? 0 : packRepository.countByCatalogPackId(catalogPackId);
    }
}
