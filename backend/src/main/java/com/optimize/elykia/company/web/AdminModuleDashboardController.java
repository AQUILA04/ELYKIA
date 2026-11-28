package com.optimize.elykia.company.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.company.application.CompanyProfileService;
import com.optimize.elykia.company.web.dto.CompanyProfileDto;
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
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
public class AdminModuleDashboardController {

    /** Mêmes permissions que les fonctionnalités du module dans le registre frontend (app-modules.registry.ts). */
    static final String MODULE_ACCESS = "hasAnyAuthority("
            + "'ROLE_ADMIN',"
            + "'ROLE_AUDIT',"
            + "'ROLE_DEL_USER',"
            + "'ROLE_EDIT_USER',"
            + "'ROLE_GESTIONNAIRE')";

    private final CompanyProfileService companyProfileService;

    @GetMapping("/dashboard")
    @PreAuthorize(MODULE_ACCESS)
    public ResponseEntity<Response> getDashboard(@RequestParam(defaultValue = "MONTH") String period,
            Authentication authentication
    ) {
        CompanyProfileDto profile = companyProfileService.getCurrentProfile();

        NavigationContracts.ModuleDashboardDto dto = new NavigationContracts.ModuleDashboardDto(
                "admin",
                period,
                Instant.now().toString(),
                List.of(
                        new NavigationContracts.DashboardKpiDto("admin.company", "Entreprise", profile.shortName() != null ? profile.shortName() : profile.companyName(), profile.companyName(), "primary", "ROLE_ADMIN"),
                        new NavigationContracts.DashboardKpiDto("admin.theme", "Version charte", "v" + profile.themeVersion(), profile.fontSans() + " · " + profile.radiusPreset(), "accent", "ROLE_ADMIN"),
                        new NavigationContracts.DashboardKpiDto("admin.logo", "Logos", (profile.hasLogo() ? "Principal" : "Défaut") + " / " + (profile.hasLogoMark() ? "Carré" : "Initiales"), "Identité visuelle", "ok", "ROLE_ADMIN")
                ),
                List.of(),
                "Configuration de la charte",
                List.of(
                        new NavigationContracts.DashboardPanelRowDto("Couleur primaire", profile.primaryColor(), 100, "primary"),
                        new NavigationContracts.DashboardPanelRowDto("Police interface", profile.fontSans(), 100, "accent"),
                        new NavigationContracts.DashboardPanelRowDto("Arrondis", profile.radiusPreset(), 100, "ok")
                ),
                "Accès rapides Administration",
                List.of("Fonctionnalité", "Rôle", "Statut"),
                List.of(
                        new NavigationContracts.DashboardTableRowDto("company", "Entreprise & Charte", "Couleurs, polices, arrondis et logos sans code", "Marque", "Actif", "primary", "/administration/entreprise"),
                        new NavigationContracts.DashboardTableRowDto("params", "Paramètres généraux", "Règles métier et options applicatives", "Système", "Actif", "ok", "/parameters"),
                        new NavigationContracts.DashboardTableRowDto("users", "Utilisateurs & Profils", "Gestion des accès et permissions", "Sécurité", "Actif", "accent", "/user/list")
                )
        );
        return ResponseEntity.ok(ResponseUtil.successResponse(ModuleDashboardAccess.restrictToCaller(dto, authentication)));
    }
}
