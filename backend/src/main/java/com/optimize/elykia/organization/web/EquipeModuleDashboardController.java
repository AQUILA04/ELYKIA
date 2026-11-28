package com.optimize.elykia.organization.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.organization.infrastructure.persistence.AgencyRepository;
import com.optimize.elykia.organization.infrastructure.persistence.LocalityRepository;
import com.optimize.elykia.organization.infrastructure.persistence.PromoterRepository;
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

/**
 * Tableau de bord Organisation & Équipe : référentiel (agences, commerciaux, localités).
 * Ces chiffres décrivent l'état actuel et ne dépendent pas de la période choisie.
 */
@RestController
@RequestMapping("/api/v1/equipe")
@RequiredArgsConstructor
public class EquipeModuleDashboardController {

    /** Mêmes permissions que les fonctionnalités du module dans le registre frontend (app-modules.registry.ts). */
    static final String MODULE_ACCESS = "hasAnyAuthority("
            + "'ROLE_ADMIN',"
            + "'ROLE_CONSULT_AGENCY_DEPOSIT',"
            + "'ROLE_EDIT_AGENCY_DEPOSIT',"
            + "'ROLE_EDIT_LOCALITY',"
            + "'ROLE_LOCALITY',"
            + "'ROLE_MANAGE_COMMERCIAL_STAFF',"
            + "'ROLE_RECRUITMENT')";

    private final AgencyRepository agencyRepository;
    private final PromoterRepository promoterRepository;
    private final LocalityRepository localityRepository;

    @GetMapping("/dashboard")
    @PreAuthorize(MODULE_ACCESS)
    public ResponseEntity<Response> getDashboard(
            @RequestParam(defaultValue = "MONTH") String period,
            Authentication authentication
    ) {
        long agencies = agencyRepository.count();
        long promoters = promoterRepository.count();
        long localities = localityRepository.count();

        NavigationContracts.ModuleDashboardDto dto = ModuleDashboardBuilder.forModule("equipe", DashboardPeriod.parse(period))
                .kpi("agencies", "Agences", ModuleDashboardBuilder.count(agencies),
                        "Référentiel actuel", "primary", "ROLE_CONSULT_AGENCY_DEPOSIT")
                .kpi("promoters", "Commerciaux", ModuleDashboardBuilder.count(promoters),
                        "Référentiel actuel", "accent", "ROLE_MANAGE_COMMERCIAL_STAFF")
                .kpi("localities", "Localités", ModuleDashboardBuilder.count(localities),
                        "Zones desservies", "ok", "ROLE_LOCALITY")
                .panel("Couverture")
                .panelRow("Commerciaux par agence", agencies > 0 ? ModuleDashboardBuilder.count(promoters / agencies) : "0", 100, "primary")
                .panelRow("Localités par agence", agencies > 0 ? ModuleDashboardBuilder.count(localities / agencies) : "0", 100, "accent")
                .table("Accès rapides")
                .link("accounts", "Comptes commerciaux", "Affectations et périodes d'exercice", "/commercial/accounts")
                .link("staff", "Personnel commercial", "Annuaire du personnel", "/commercial/staff")
                .link("agencies", "Agences", "Gestion multi-agences", "/gestion/list")
                .link("recruitment", "Recrutement", "Offres et candidatures", "/recruitment/offers")
                .build();
        return ResponseEntity.ok(ResponseUtil.successResponse(ModuleDashboardAccess.restrictToCaller(dto, authentication)));
    }
}
