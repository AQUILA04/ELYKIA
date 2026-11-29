package com.optimize.elykia.reporting.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.reporting.domain.MonthlyReportRun;
import com.optimize.elykia.reporting.domain.MonthlyReportRunStatus;
import com.optimize.elykia.reporting.infrastructure.persistence.MonthlyReportRunRepository;
import com.optimize.elykia.shared.navigation.DashboardPeriod;
import com.optimize.elykia.shared.navigation.ModuleDashboardAccess;
import com.optimize.elykia.shared.navigation.ModuleDashboardBuilder;
import com.optimize.elykia.shared.navigation.NavigationContracts;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.EnumSet;
import java.util.Optional;

/**
 * Tableau de bord Pilotage & Rapports : état du dernier rapport mensuel (commerciaux traités),
 * rapports mensuels en échec ou incomplets.
 */
@RestController
@RequestMapping("/api/v1/pilotage")
@RequiredArgsConstructor
public class PilotageModuleDashboardController {

    /** Mêmes permissions que les fonctionnalités du module dans le registre frontend (app-modules.registry.ts). */
    static final String MODULE_ACCESS = "hasAnyAuthority("
            + "'ROLE_ADMIN',"
            + "'ROLE_GESTIONNAIRE',"
            + "'ROLE_RECOVERY_MANAGER',"
            + "'ROLE_REPORT')";

    private static final String REPORT = "ROLE_REPORT";
    private static final EnumSet<MonthlyReportRunStatus> NEEDS_ACTION = EnumSet.of(
            MonthlyReportRunStatus.FAILED, MonthlyReportRunStatus.PARTIAL, MonthlyReportRunStatus.COMPLETED_WITH_PENDING);

    private final MonthlyReportRunRepository monthlyReportRunRepository;

    @GetMapping("/dashboard")
    @PreAuthorize(MODULE_ACCESS)
    public ResponseEntity<Response> getDashboard(
            @RequestParam(defaultValue = "MONTH") String period,
            Authentication authentication
    ) {
        DashboardPeriod dashboardPeriod = DashboardPeriod.parse(period);
        Optional<MonthlyReportRun> last = monthlyReportRunRepository
                .findAllByOrderByCreatedDateDesc(PageRequest.of(0, 1))
                .stream()
                .findFirst();
        long needsAction = monthlyReportRunRepository.countByStatusIn(NEEDS_ACTION);

        String lastLabel = last.map(run -> String.format("%02d/%d", run.getMonth(), run.getYear())).orElse("Aucun");
        String lastStatus = last.map(run -> statusLabel(run.getStatus())).orElse("Pas encore généré");
        long done = last.map(run -> (long) nullToZero(run.getCompletedCommercialCount())).orElse(0L);
        long total = last.map(run -> (long) nullToZero(run.getTotalCommercialCount())).orElse(0L);
        String lastTone = last.map(run -> NEEDS_ACTION.contains(run.getStatus()) ? "late" : "ok").orElse("primary");

        NavigationContracts.ModuleDashboardDto dto = ModuleDashboardBuilder.forModule("pilotage", dashboardPeriod)
                .kpi("last-monthly", "Dernier rapport mensuel", lastLabel, lastStatus, lastTone, REPORT)
                .kpi("commercials", "Commerciaux traités", done + " / " + total,
                        "Dans le dernier rapport mensuel", done < total ? "late" : "ok", REPORT)
                .kpi("needs-action", "Rapports à reprendre", ModuleDashboardBuilder.count(needsAction),
                        "En échec ou incomplets", needsAction > 0 ? "late" : "ok", REPORT)
                .attentionIfAny("monthly", NavigationContracts.AttentionSeverity.LATE, "Rapports mensuels à reprendre",
                        needsAction + " rapport(s) en échec ou incomplet(s).", needsAction, "/report/monthly", "Ouvrir")
                .panel("Dernier rapport mensuel")
                .panelRow("Commerciaux traités", done, total, "ok")
                .panelRow("Commerciaux restants", Math.max(0, total - done), total, "late")
                .table("Accès rapides")
                .link("daily", "Pilotage des commerciaux", "Encaissements et versements du jour", "/report/daily")
                .link("bi", "Tableau de bord BI", "Ventes, stock et recouvrement", "/bi")
                .link("monthly", "Rapports mensuels", "Arrêtés consolidés et exports PDF", "/report/monthly")
                .build();
        return ResponseEntity.ok(ResponseUtil.successResponse(ModuleDashboardAccess.restrictToCaller(dto, authentication)));
    }

    private static int nullToZero(Integer value) {
        return value == null ? 0 : value;
    }

    private static String statusLabel(MonthlyReportRunStatus status) {
        if (status == null) {
            return "Statut inconnu";
        }
        return switch (status) {
            case PENDING -> "En attente";
            case AGGREGATING, GENERATING -> "En cours de génération";
            case COMPLETED -> "Terminé";
            case COMPLETED_WITH_PENDING -> "Terminé avec des commerciaux en attente";
            case PARTIAL -> "Incomplet";
            case FAILED -> "En échec";
        };
    }
}
