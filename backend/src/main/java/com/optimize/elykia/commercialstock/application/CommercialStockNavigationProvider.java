package com.optimize.elykia.commercialstock.application;

import com.optimize.elykia.commercialstock.api.CommercialStockRequestStatus;
import com.optimize.elykia.commercialstock.api.CommercialStockReturnStatus;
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
import java.util.Set;

/**
 * Demandes de sortie et retours de stock commercial encore à traiter (créés ou validés, pas encore
 * livrés ou reçus). Un utilisateur d'agence ne voit que les flux de son agence.
 */
@Component
@RequiredArgsConstructor
public class CommercialStockNavigationProvider implements AttentionPointProvider, FeatureBadgeProvider {

    private static final String[] STOCK_PERMISSIONS =
            {"ROLE_STOCK_MANAGEMENT", "ROLE_STOREKEEPER", "ROLE_STOREKEEPER_MANAGER", "ROLE_ADMIN"};
    private static final Set<CommercialStockRequestStatus> OPEN_REQUESTS =
            Set.of(CommercialStockRequestStatus.CREATED, CommercialStockRequestStatus.VALIDATED,
                    CommercialStockRequestStatus.PREPARED);
    private static final Set<CommercialStockReturnStatus> OPEN_RETURNS =
            Set.of(CommercialStockReturnStatus.CREATED, CommercialStockReturnStatus.INSPECTED, CommercialStockReturnStatus.VALIDATED);

    private final CommercialStockRequestRepository requestRepository;
    private final CommercialStockReturnRepository returnRepository;

    @Override
    public List<NavigationContracts.AttentionPointDto> provideAttentionPoints(
            NavigationContracts.NavigationUserContext context
    ) {
        List<NavigationContracts.AttentionPointDto> points = new ArrayList<>();
        if (!context.hasAnyAuthority(STOCK_PERMISSIONS)) {
            return points;
        }
        long requests = openRequests(context);
        if (requests > 0) {
            points.add(new NavigationContracts.AttentionPointDto(
                    "stock-requests", "stock", NavigationContracts.AttentionSeverity.WARN.code(),
                    "Demandes de sortie à traiter",
                    requests + " demande(s) créée(s) ou validée(s) en attente de livraison.",
                    requests, "/stock/request", "Traiter"));
        }
        long returns = openReturns(context);
        if (returns > 0) {
            points.add(new NavigationContracts.AttentionPointDto(
                    "stock-returns", "stock", NavigationContracts.AttentionSeverity.INFO.code(),
                    "Retours de stock à réceptionner",
                    returns + " retour(s) en attente de réception.",
                    returns, "/stock/return", "Ouvrir"));
        }
        return points;
    }

    @Override
    public Map<String, Long> provideBadges(NavigationContracts.NavigationUserContext context) {
        Map<String, Long> badges = new LinkedHashMap<>();
        if (!context.hasAnyAuthority(STOCK_PERMISSIONS)) {
            return badges;
        }
        long requests = openRequests(context);
        if (requests > 0) {
            badges.put("stock.demandes", requests);
        }
        long returns = openReturns(context);
        if (returns > 0) {
            badges.put("stock.retours", returns);
        }
        return badges;
    }

    private long openRequests(NavigationContracts.NavigationUserContext context) {
        return context.isAgencyScoped()
                ? requestRepository.countByStatusInAndAgencyId(OPEN_REQUESTS, context.agencyId())
                : requestRepository.countByStatusIn(OPEN_REQUESTS);
    }

    private long openReturns(NavigationContracts.NavigationUserContext context) {
        return context.isAgencyScoped()
                ? returnRepository.countByStatusInAndAgencyId(OPEN_RETURNS, context.agencyId())
                : returnRepository.countByStatusIn(OPEN_RETURNS);
    }
}
