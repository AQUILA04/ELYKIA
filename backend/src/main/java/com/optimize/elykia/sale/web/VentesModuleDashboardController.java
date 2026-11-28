package com.optimize.elykia.sale.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.sale.domain.OrderStatus;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRecoveryQueryRepository;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import com.optimize.elykia.sale.infrastructure.persistence.OrderRepository;
import com.optimize.elykia.shared.navigation.NavigationContracts;
import org.springframework.security.access.prepost.PreAuthorize;
import com.optimize.elykia.shared.navigation.ModuleDashboardAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/v1/ventes")
@RequiredArgsConstructor
public class VentesModuleDashboardController {

    /** Mêmes permissions que les fonctionnalités du module dans le registre frontend (app-modules.registry.ts). */
    static final String MODULE_ACCESS = "hasAnyAuthority("
            + "'ROLE_ADMIN',"
            + "'ROLE_CONSULT_CREDIT',"
            + "'ROLE_DEBT_MANAGEMENT',"
            + "'ROLE_GESTIONNAIRE',"
            + "'ROLE_PROMOTER',"
            + "'ROLE_RATTRAPAGE',"
            + "'ROLE_RECOVERY_MANAGER',"
            + "'ROLE_STOREKEEPER')";

    private final CreditRepository creditRepository;
    private final CreditRecoveryQueryRepository creditRecoveryQueryRepository;
    private final OrderRepository orderRepository;

    @GetMapping("/dashboard")
    @PreAuthorize(MODULE_ACCESS)
    public ResponseEntity<Response> getDashboard(
            @RequestParam(defaultValue = "MONTH") String period,
            Authentication authentication
    ) {
        long totalCredits = creditRepository.count();
        long inProgress = creditRecoveryQueryRepository.countEnabledInProgress(null);
        long pendingOrders = orderRepository.countByStatus(OrderStatus.PENDING);

        int activeRatio = totalCredits > 0 ? (int) Math.min(100, Math.round((inProgress * 100.0) / totalCredits)) : 0;

        NavigationContracts.ModuleDashboardDto dto = new NavigationContracts.ModuleDashboardDto(
                "ventes",
                period,
                Instant.now().toString(),
                List.of(
                        new NavigationContracts.DashboardKpiDto("ventes.active", "Crédits en cours", String.valueOf(inProgress), "Portefeuille actif", "primary", "ROLE_CONSULT_CREDIT"),
                        new NavigationContracts.DashboardKpiDto("ventes.total", "Total dossiers", String.valueOf(totalCredits), "Historique cumulé", "accent", "ROLE_CONSULT_CREDIT"),
                        new NavigationContracts.DashboardKpiDto("ventes.orders", "Commandes en attente", String.valueOf(pendingOrders), "À valider", pendingOrders > 0 ? "late" : "ok", "ROLE_CONSULT_ORDER"),
                        new NavigationContracts.DashboardKpiDto("ventes.ratio", "Part active", activeRatio + " %", "Crédits en cours / total", "ok", "ROLE_CONSULT_CREDIT")
                ),
                pendingOrders > 0
                        ? List.of(new NavigationContracts.AttentionPointDto(
                                "ventes-orders", "ventes", "warn",
                                "Commandes en attente", pendingOrders + " commande(s) à traiter",
                                pendingOrders, "/orders", "Ouvrir"))
                        : List.of(),
                "Répartition du portefeuille",
                List.of(
                        new NavigationContracts.DashboardPanelRowDto("Crédits en cours", String.valueOf(inProgress), activeRatio, "primary"),
                        new NavigationContracts.DashboardPanelRowDto("Commandes en attente", String.valueOf(pendingOrders), pendingOrders > 0 ? 35 : 0, "warn")
                ),
                "Accès rapides Ventes & Recouvrement",
                List.of("Fonctionnalité", "Description", "Accès"),
                List.of(
                        new NavigationContracts.DashboardTableRowDto("late", "Retards", "Dossiers en retard de recouvrement", "Suivi", "Prioritaire", "late", "/credit/late"),
                        new NavigationContracts.DashboardTableRowDto("echeance", "Échéances", "Échéances à venir et du jour", "Calendrier", "Actif", "primary", "/credit/echeance"),
                        new NavigationContracts.DashboardTableRowDto("recouvrements", "Recouvrements", "Encaissements et historiques", "Journal", "Actif", "ok", "/credit/recouvrements"),
                        new NavigationContracts.DashboardTableRowDto("carnet", "Écarts de carnet", "Contrôles et décisions d’écarts", "Contrôle", "Actif", "warn", "/carnet-ecarts")
                )
        );
        return ResponseEntity.ok(ResponseUtil.successResponse(ModuleDashboardAccess.restrictToCaller(dto, authentication)));
    }
}
