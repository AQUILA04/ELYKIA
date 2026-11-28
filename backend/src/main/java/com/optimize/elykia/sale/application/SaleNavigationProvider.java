package com.optimize.elykia.sale.application;

import com.optimize.elykia.sale.domain.OrderStatus;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRecoveryQueryRepository;
import com.optimize.elykia.sale.infrastructure.persistence.OrderRepository;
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
public class SaleNavigationProvider implements AttentionPointProvider, FeatureBadgeProvider {

    private final CreditRecoveryQueryRepository creditRecoveryQueryRepository;
    private final OrderRepository orderRepository;

    @Override
    public List<NavigationContracts.AttentionPointDto> provideAttentionPoints(
            NavigationContracts.NavigationUserContext context
    ) {
        List<NavigationContracts.AttentionPointDto> points = new ArrayList<>();
        if (!context.isAgencyScoped() && context.hasAnyAuthority("ROLE_CONSULT_ORDER", "ROLE_EDIT_ORDER", "ROLE_ADMIN")) {
            long pendingOrders = orderRepository.countByStatus(OrderStatus.PENDING);
            if (pendingOrders > 0) {
                points.add(new NavigationContracts.AttentionPointDto(
                        "clients-pending-orders",
                        "clients",
                        NavigationContracts.AttentionSeverity.WARN.code(),
                        "Commandes en attente de validation",
                        pendingOrders + " commande(s) attendent une décision.",
                        pendingOrders,
                        "/orders",
                        "Traiter"
                ));
            }
        }
        if (context.hasAnyAuthority("ROLE_CONSULT_CREDIT", "ROLE_ADMIN")) {
            String scopedCommercial = resolveCommercialScope(context);
            long inProgress = creditRecoveryQueryRepository.countEnabledInProgress(scopedCommercial);
            if (inProgress > 0) {
                points.add(new NavigationContracts.AttentionPointDto(
                        "ventes-in-progress",
                        "ventes",
                        NavigationContracts.AttentionSeverity.INFO.code(),
                        "Ventes à crédit en cours",
                        inProgress + " dossier(s) actifs dans le portefeuille.",
                        inProgress,
                        "/credit/list",
                        "Consulter"
                ));
            }
        }
        return points;
    }

    @Override
    public Map<String, Long> provideBadges(NavigationContracts.NavigationUserContext context) {
        Map<String, Long> badges = new LinkedHashMap<>();
        if (!context.isAgencyScoped() && context.hasAnyAuthority("ROLE_CONSULT_ORDER", "ROLE_EDIT_ORDER", "ROLE_ADMIN")) {
            long pendingOrders = orderRepository.countByStatus(OrderStatus.PENDING);
            if (pendingOrders > 0) {
                badges.put("clients.commandes", pendingOrders);
            }
        }
        return badges;
    }

    private static String resolveCommercialScope(NavigationContracts.NavigationUserContext context) {
        boolean isGlobal = !context.isAgencyScoped()
                && context.hasAnyAuthority("ROLE_ADMIN", "ROLE_GESTIONNAIRE", "ROLE_REPORT", "ROLE_RECOVERY_MANAGER");
        return isGlobal ? null : context.username();
    }
}
