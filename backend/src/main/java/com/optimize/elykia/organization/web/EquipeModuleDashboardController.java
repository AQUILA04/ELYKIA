package com.optimize.elykia.organization.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.organization.infrastructure.persistence.AgencyRepository;
import com.optimize.elykia.organization.infrastructure.persistence.LocalityRepository;
import com.optimize.elykia.organization.infrastructure.persistence.PromoterRepository;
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
    public ResponseEntity<Response> getDashboard(@RequestParam(defaultValue = "MONTH") String period,
            Authentication authentication
    ) {
        long agencies = agencyRepository.count();
        long promoters = promoterRepository.count();
        long localities = localityRepository.count();

        NavigationContracts.ModuleDashboardDto dto = new NavigationContracts.ModuleDashboardDto(
                "equipe",
                period,
                Instant.now().toString(),
                List.of(
                        new NavigationContracts.DashboardKpiDto("equipe.agencies", "Agences", String.valueOf(agencies), "Sites configurés", "primary", "ROLE_CONSULT_AGENCY_DEPOSIT"),
                        new NavigationContracts.DashboardKpiDto("equipe.promoters", "Commerciaux", String.valueOf(promoters), "Promoteurs enregistrés", "accent", "ROLE_MANAGE_COMMERCIAL_STAFF"),
                        new NavigationContracts.DashboardKpiDto("equipe.localities", "Localités", String.valueOf(localities), "Zones desservies", "ok", "ROLE_LOCALITY")
                ),
                List.of(),
                "Structure territoriale",
                List.of(
                        new NavigationContracts.DashboardPanelRowDto("Agences", String.valueOf(agencies), 100, "primary"),
                        new NavigationContracts.DashboardPanelRowDto("Commerciaux", String.valueOf(promoters), 100, "accent"),
                        new NavigationContracts.DashboardPanelRowDto("Localités", String.valueOf(localities), 100, "ok")
                ),
                "Accès rapides Organisation & Équipe",
                List.of("Fonctionnalité", "Portée", "Statut"),
                List.of(
                        new NavigationContracts.DashboardTableRowDto("accounts", "Comptes commerciaux", "Affectations et périodes d’exercice", "Équipe", "Actif", "primary", "/commercial/accounts"),
                        new NavigationContracts.DashboardTableRowDto("staff", "Personnel commercial", "Annuaire du personnel", "RH", "Actif", "ok", "/commercial/staff"),
                        new NavigationContracts.DashboardTableRowDto("agencies", "Agences", "Gestion multi-agences", "Réseau", "Actif", "accent", "/gestion/list")
                )
        );
        return ResponseEntity.ok(ResponseUtil.successResponse(ModuleDashboardAccess.restrictToCaller(dto, authentication)));
    }
}
