package com.optimize.elykia.commercialstock.application;

import com.optimize.elykia.commercialstock.infrastructure.persistence.CommercialStockRequestRepository;
import com.optimize.elykia.commercialstock.infrastructure.persistence.CommercialStockReturnRepository;
import com.optimize.elykia.shared.navigation.AttentionPointProvider;
import com.optimize.elykia.shared.navigation.FeatureBadgeProvider;
import com.optimize.elykia.shared.navigation.NavigationContracts;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class CommercialStockNavigationProvider implements AttentionPointProvider, FeatureBadgeProvider {

    private final CommercialStockRequestRepository requestRepository;
    private final CommercialStockReturnRepository returnRepository;

    @Override
    public List<NavigationContracts.AttentionPointDto> provideAttentionPoints(
            NavigationContracts.NavigationUserContext context
    ) {
        List<NavigationContracts.AttentionPointDto> points = new ArrayList<>();
        if (!context.isAgencyScoped() && context.hasAnyAuthority("ROLE_STOCK_MANAGEMENT", "ROLE_STOREKEEPER", "ROLE_STOREKEEPER_MANAGER", "ROLE_ADMIN")) {
            long requestsCount = requestRepository.count();
            long returnsCount = returnRepository.count();
            if (requestsCount > 0) {
                points.add(new NavigationContracts.AttentionPointDto(
                        "stock-requests",
                        "stock",
                        NavigationContracts.AttentionSeverity.INFO.code(),
                        "Demandes de sortie commerciales",
                        requestsCount + " demande(s) enregistrée(s) dans le flux unifié.",
                        requestsCount,
                        "/stock/request",
                        "Ouvrir"
                ));
            }
            if (returnsCount > 0) {
                points.add(new NavigationContracts.AttentionPointDto(
                        "stock-returns",
                        "stock",
                        NavigationContracts.AttentionSeverity.INFO.code(),
                        "Retours de stock commercial",
                        returnsCount + " retour(s) enregistré(s).",
                        returnsCount,
                        "/stock/return",
                        "Consulter"
                ));
            }
        }
        return points;
    }

    @Override
    public Map<String, Long> provideBadges(NavigationContracts.NavigationUserContext context) {
        Map<String, Long> badges = new LinkedHashMap<>();
        if (!context.isAgencyScoped() && context.hasAnyAuthority("ROLE_STOCK_MANAGEMENT", "ROLE_STOREKEEPER", "ROLE_STOREKEEPER_MANAGER", "ROLE_ADMIN")) {
            long requestsCount = requestRepository.count();
            if (requestsCount > 0) {
                badges.put("stock.demandes", requestsCount);
            }
        }
        return badges;
    }
}
