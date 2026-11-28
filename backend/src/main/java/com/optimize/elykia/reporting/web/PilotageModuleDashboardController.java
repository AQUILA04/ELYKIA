package com.optimize.elykia.reporting.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.shared.navigation.NavigationContracts;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.prepost.PreAuthorize;
import com.optimize.elykia.shared.navigation.ModuleDashboardAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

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

    @GetMapping("/dashboard")
    @PreAuthorize(MODULE_ACCESS)
    public ResponseEntity<Response> getDashboard(@RequestParam(defaultValue = "MONTH") String period,
            Authentication authentication
    ) {
        NavigationContracts.ModuleDashboardDto dto = new NavigationContracts.ModuleDashboardDto(
                "pilotage",
                period,
                Instant.now().toString(),
                List.of(
                        new NavigationContracts.DashboardKpiDto("pilotage.cockpit", "Pilotage commerciaux", "Actif", "Suivi encaissements & versements", "primary", "ROLE_REPORT"),
                        new NavigationContracts.DashboardKpiDto("pilotage.bi", "Analytique BI", "Actif", "Indicateurs ventes, stock & recouvrement", "accent", "ROLE_REPORT"),
                        new NavigationContracts.DashboardKpiDto("pilotage.monthly", "Rapports mensuels", "Actif", "Arrêtés consolidés et exports PDF", "ok", "ROLE_REPORT")
                ),
                List.of(),
                "Outils de pilotage",
                List.of(
                        new NavigationContracts.DashboardPanelRowDto("Pilotage journalier", "Temps réel", 100, "primary"),
                        new NavigationContracts.DashboardPanelRowDto("Analytique BI", "Consolidé", 100, "accent")
                ),
                "Tableaux de bord et rapports",
                List.of("Rapport", "Usage", "Accès"),
                List.of(
                        new NavigationContracts.DashboardTableRowDto("daily", "Pilotage des commerciaux", "Dû à la caisse, versements, écarts et portefeuille", "Quotidien", "Recommandé", "primary", "/report/daily"),
                        new NavigationContracts.DashboardTableRowDto("bi", "Tableau de bord BI", "Tendances commerciales et recouvrement", "Analytique", "Actif", "accent", "/bi"),
                        new NavigationContracts.DashboardTableRowDto("monthly", "Rapports mensuels", "Synthèses mensuelles PDF et Excel", "Mensuel", "Actif", "ok", "/report/monthly")
                )
        );
        return ResponseEntity.ok(ResponseUtil.successResponse(ModuleDashboardAccess.restrictToCaller(dto, authentication)));
    }
}
