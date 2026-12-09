package com.optimize.elykia.tontine.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.shared.navigation.DashboardPeriod;
import com.optimize.elykia.shared.navigation.ModuleDashboardAccess;
import com.optimize.elykia.shared.navigation.ModuleDashboardBuilder;
import com.optimize.elykia.shared.navigation.NavigationContracts;
import com.optimize.elykia.tontine.application.TontineDashboardV2Service;
import com.optimize.elykia.tontine.domain.TontineMoney;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Tableau de bord du module Tontine alimenté par les indicateurs §7 (TontineDashboardV2Service). */
@RestController
@RequestMapping("/api/v1/tontine")
@RequiredArgsConstructor
public class TontineModuleDashboardController {

    static final String MODULE_ACCESS = "hasAnyAuthority("
            + "'ROLE_ADMIN',"
            + "'ROLE_CONSULT_TONTINE',"
            + "'ROLE_CONSULT_TONTINE_COLLECTION_RESET',"
            + "'ROLE_DEL_TONTINE',"
            + "'ROLE_EDIT_TONTINE',"
            + "'ROLE_RESET_TONTINE_COLLECTIONS',"
            + "'ROLE_TONTINE',"
            + "'ROLE_TONTINE_COLLECT',"
            + "'ROLE_TONTINE_ORDER_VALIDATE',"
            + "'ROLE_TONTINE_DELIVER',"
            + "'ROLE_TONTINE_SESSION_MANAGE')";

    private static final String CONSULT = "ROLE_CONSULT_TONTINE";

    private final TontineDashboardV2Service dashboardV2Service;

    @GetMapping("/dashboard")
    @PreAuthorize(MODULE_ACCESS)
    public ResponseEntity<Response> getDashboard(
            @RequestParam(defaultValue = "MONTH") String period,
            Authentication authentication
    ) {
        DashboardPeriod dashboardPeriod = DashboardPeriod.parse(period);
        TontineDashboardV2Service.TontineDashboardView v2 = dashboardV2Service.getDashboard(null, period);

        ModuleDashboardBuilder builder = ModuleDashboardBuilder.forModule("tontine", dashboardPeriod)
                .kpi("heldSavings", "Épargne détenue", TontineMoney.formatFcfa(v2.heldSavings()) + " F",
                        "Engagement clients (" + v2.activeMembersCount() + " actifs)", "primary", CONSULT)
                .kpi("societyShare", "Part société acquise", TontineMoney.formatFcfa(v2.acquiredSocietyShare()) + " F",
                        "Politique V3", "accent", CONSULT)
                .kpi("dormants", "Membres dormants", ModuleDashboardBuilder.count(v2.dormantMembersCount()),
                        "Sans cotisation > " + v2.dormantThresholdDays() + " j",
                        v2.dormantMembersCount() > 0 ? "late" : "ok", CONSULT)
                .kpi("inbox", "À traiter / rejets", ModuleDashboardBuilder.count(
                                v2.pendingCancelRequestsCount() + v2.pendingMembershipRequestsCount() + v2.unresolvedRejectionsCount()),
                        v2.pendingCancelRequestsCount() + " annulations · " + v2.unresolvedRejectionsCount() + " rejets",
                        (v2.pendingCancelRequestsCount() + v2.unresolvedRejectionsCount()) > 0 ? "late" : "ok", CONSULT);

        for (TontineDashboardV2Service.DashboardAttentionItem item : v2.attentions()) {
            NavigationContracts.AttentionSeverity sev = switch (item.severity()) {
                case "LATE" -> NavigationContracts.AttentionSeverity.LATE;
                case "WARN" -> NavigationContracts.AttentionSeverity.WARN;
                default -> NavigationContracts.AttentionSeverity.INFO;
            };
            builder.attentionIfAny(item.id(), sev, item.title(), item.detail(), item.count(), item.route(), item.actionLabel());
        }

        long pipelineTotal = v2.ordersToPlaceCount() + v2.ordersAwaitingValidationCount()
                + v2.ordersValidatedCount() + v2.ordersReadyCount() + v2.ordersDeliveredCount();

        NavigationContracts.ModuleDashboardDto dto = builder
                .panel("Pipeline commandes & remises")
                .panelRow("En attente de validation", v2.ordersAwaitingValidationCount(), pipelineTotal, "warn")
                .panelRow("Validées / prêtes", v2.ordersValidatedCount() + v2.ordersReadyCount(), pipelineTotal, "primary")
                .panelRow("Livrées", v2.ordersDeliveredCount(), pipelineTotal, "ok")
                .table("Accès rapides")
                .link("overview", "Vue d'ensemble Tontine", "Pilotage complet par agence et session", "/tontine")
                .link("sessions", "Sessions", "Sessions annuelles par agence et extraordinaires", "/tontine/sessions")
                .link("members", "Membres", "Liste paginée, dormants et fiches", "/tontine/members")
                .link("collections", "Collectes", "Registre deux dates et reçus PDF", "/tontine/collections")
                .link("orders", "Commandes", "Pipeline validation et préparation", "/tontine/orders")
                .link("inbox", "Demandes & rejets", "Annulations, adhésions espace client et rejets", "/tontine/inbox")
                .link("closure", "Clôture de session", "Préparation 7 points et fiche PDF", "/tontine/closure")
                .build();

        return ResponseEntity.ok(ResponseUtil.successResponse(ModuleDashboardAccess.restrictToCaller(dto, authentication)));
    }
}
