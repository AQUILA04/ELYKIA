package com.optimize.elykia.sale.application;

import com.optimize.elykia.sale.domain.OrderStatus;
import com.optimize.elykia.sale.infrastructure.persistence.OrderRepository;
import com.optimize.elykia.sale.web.dto.CreditLateSummaryDTO;
import com.optimize.elykia.shared.navigation.AttentionPointProvider;
import com.optimize.elykia.shared.navigation.FeatureBadgeProvider;
import com.optimize.elykia.shared.navigation.ModuleDashboardBuilder;
import com.optimize.elykia.shared.navigation.NavigationContracts;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Points d'attention et compteurs du menu pour les ventes à crédit (retards) et les commandes en attente.
 * Les retards sont limités au portefeuille du commercial connecté sauf pour un profil à vue globale.
 */
@Component
@RequiredArgsConstructor
public class SaleNavigationProvider implements AttentionPointProvider, FeatureBadgeProvider {

    static final String[] CREDIT_PERMISSIONS = {"ROLE_CONSULT_CREDIT", "ROLE_ADMIN"};
    static final String[] ORDER_PERMISSIONS = {"ROLE_CONSULT_ORDER", "ROLE_EDIT_ORDER", "ROLE_ADMIN"};

    private final CreditLateService creditLateService;
    private final OrderRepository orderRepository;

    @Override
    public List<NavigationContracts.AttentionPointDto> provideAttentionPoints(
            NavigationContracts.NavigationUserContext context
    ) {
        List<NavigationContracts.AttentionPointDto> points = new ArrayList<>();
        if (context.hasAnyAuthority(CREDIT_PERMISSIONS)) {
            CreditLateSummaryDTO late = creditLateService.getSummary(resolveCommercialScope(context), null, null);
            if (late.getTotalLate() > 0) {
                points.add(new NavigationContracts.AttentionPointDto(
                        "ventes-late",
                        "ventes",
                        NavigationContracts.AttentionSeverity.LATE.code(),
                        "Crédits en retard",
                        late.getTotalLate() + " dossier(s), "
                                + ModuleDashboardBuilder.amount(late.getTotalAmountRemaining()) + " restant à recouvrer.",
                        late.getTotalLate(),
                        "/credit/late",
                        "Voir les retards"
                ));
            }
        }
        long pendingOrders = pendingOrders(context);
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
        return points;
    }

    @Override
    public Map<String, Long> provideBadges(NavigationContracts.NavigationUserContext context) {
        Map<String, Long> badges = new LinkedHashMap<>();
        if (context.hasAnyAuthority(CREDIT_PERMISSIONS)) {
            long late = creditLateService.getSummary(resolveCommercialScope(context), null, null).getTotalLate();
            if (late > 0) {
                badges.put("ventes.retards", late);
            }
        }
        long pendingOrders = pendingOrders(context);
        if (pendingOrders > 0) {
            badges.put("clients.commandes", pendingOrders);
        }
        return badges;
    }

    /** Les commandes ne portent pas d'agence : pas de total toutes agences pour un utilisateur d'agence. */
    private long pendingOrders(NavigationContracts.NavigationUserContext context) {
        if (context.isAgencyScoped() || !context.hasAnyAuthority(ORDER_PERMISSIONS)) {
            return 0;
        }
        return orderRepository.countByStatus(OrderStatus.PENDING);
    }

    public static String resolveCommercialScope(NavigationContracts.NavigationUserContext context) {
        boolean isGlobal = !context.isAgencyScoped()
                && context.hasAnyAuthority("ROLE_ADMIN", "ROLE_GESTIONNAIRE", "ROLE_REPORT", "ROLE_RECOVERY_MANAGER");
        return isGlobal ? null : context.username();
    }
}
