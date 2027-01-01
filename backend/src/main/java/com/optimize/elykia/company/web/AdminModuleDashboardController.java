package com.optimize.elykia.company.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.company.application.CompanyProfileService;
import com.optimize.elykia.company.web.dto.CompanyProfileDto;
import com.optimize.elykia.shared.navigation.DashboardPeriod;
import com.optimize.elykia.shared.navigation.ModuleDashboardAccess;
import com.optimize.elykia.shared.navigation.ModuleDashboardBuilder;
import com.optimize.elykia.shared.navigation.NavigationContracts;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Tableau de bord Administration : état de la charte de l'entreprise et accès aux réglages. */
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

    private static final String ADMIN = "ROLE_ADMIN";

    private final CompanyProfileService companyProfileService;

    @GetMapping("/dashboard")
    @PreAuthorize(MODULE_ACCESS)
    public ResponseEntity<Response> getDashboard(
            @RequestParam(defaultValue = "MONTH") String period,
            Authentication authentication
    ) {
        CompanyProfileDto profile = companyProfileService.getCurrentProfile();
        String name = profile.shortName() != null ? profile.shortName() : profile.companyName();

        NavigationContracts.ModuleDashboardDto dto = ModuleDashboardBuilder.forModule("admin", DashboardPeriod.parse(period))
                .kpi("company", "Entreprise", name, profile.companyName(), "primary", ADMIN)
                .kpi("theme", "Version de la charte", "v" + profile.themeVersion(),
                        profile.fontSans() + " · " + profile.radiusPreset(), "accent", ADMIN)
                .kpi("logo", "Logos", (profile.hasLogo() ? "Principal" : "Par défaut") + " / "
                        + (profile.hasLogoMark() ? "Carré" : "Initiales"), "Identité visuelle", "ok", ADMIN)
                .panel("Charte de l'entreprise")
                .panelRow("Couleur primaire", profile.primaryColor(), 100, "primary")
                .panelRow("Police de l'interface", profile.fontSans(), 100, "accent")
                .panelRow("Arrondis", profile.radiusPreset(), 100, "ok")
                .table("Accès rapides")
                .link("company", "Entreprise & Charte", "Couleurs, polices, arrondis et logos", "/administration/entreprise")
                .link("params", "Paramètres généraux", "Règles métier et options", "/parameters")
                .link("users", "Utilisateurs", "Comptes et accès", "/user/list")
                .link("audit", "Audit espace client", "Journal des actions clients", "/audit")
                .link("audit-mobile", "Audit mobile terrain", "Actions des commerciaux et chefs de recouvrement", "/audit/mobile")
                .build();
        return ResponseEntity.ok(ResponseUtil.successResponse(ModuleDashboardAccess.restrictToCaller(dto, authentication)));
    }
}
