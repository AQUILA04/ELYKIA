package com.optimize.elykia.tontine.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.shared.navigation.NavigationContracts;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.prepost.PreAuthorize;
import com.optimize.elykia.shared.navigation.ModuleDashboardAccess;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineDeliveryConflictRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineSessionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/v1/tontine")
@RequiredArgsConstructor
public class TontineModuleDashboardController {

    /** Mêmes permissions que les fonctionnalités du module dans le registre frontend (app-modules.registry.ts). */
    static final String MODULE_ACCESS = "hasAnyAuthority("
            + "'ROLE_ADMIN',"
            + "'ROLE_CONSULT_TONTINE',"
            + "'ROLE_CONSULT_TONTINE_COLLECTION_RESET',"
            + "'ROLE_DEL_TONTINE',"
            + "'ROLE_EDIT_TONTINE',"
            + "'ROLE_RESET_TONTINE_COLLECTIONS',"
            + "'ROLE_TONTINE')";

    private final TontineSessionRepository sessionRepository;
    private final TontineMemberRepository memberRepository;
    private final TontineDeliveryConflictRepository conflictRepository;

    @GetMapping("/dashboard")
    @PreAuthorize(MODULE_ACCESS)
    public ResponseEntity<Response> getDashboard(@RequestParam(defaultValue = "MONTH") String period,
            Authentication authentication
    ) {
        long sessions = sessionRepository.count();
        long members = memberRepository.count();
        long conflicts = conflictRepository.count();

        NavigationContracts.ModuleDashboardDto dto = new NavigationContracts.ModuleDashboardDto(
                "tontine",
                period,
                Instant.now().toString(),
                List.of(
                        new NavigationContracts.DashboardKpiDto("tontine.sessions", "Sessions", String.valueOf(sessions), "Annuelles & supplémentaires", "primary", "ROLE_CONSULT_TONTINE"),
                        new NavigationContracts.DashboardKpiDto("tontine.members", "Membres inscrits", String.valueOf(members), "Adhésions cumulées", "accent", "ROLE_CONSULT_TONTINE"),
                        new NavigationContracts.DashboardKpiDto("tontine.conflicts", "Doublons journalisés", String.valueOf(conflicts), "Contrôle multi-tablettes", conflicts > 0 ? "late" : "ok", "ROLE_DEL_TONTINE")
                ),
                conflicts > 0
                        ? List.of(new NavigationContracts.AttentionPointDto(
                                "tontine-conflicts", "tontine", "late",
                                "Doublons tontine", conflicts + " conflit(s) à examiner",
                                conflicts, "/tontine/doublons", "Voir"))
                        : List.of(),
                "Synthèse Tontine",
                List.of(
                        new NavigationContracts.DashboardPanelRowDto("Sessions actives & historiques", String.valueOf(sessions), 100, "primary"),
                        new NavigationContracts.DashboardPanelRowDto("Membres", String.valueOf(members), 100, "ok")
                ),
                "Accès rapides Tontine",
                List.of("Fonctionnalité", "Portée", "Statut"),
                List.of(
                        new NavigationContracts.DashboardTableRowDto("sessions", "Sessions & membres", "Gestion des sessions annuelles et extra", "Tontine", "Actif", "primary", "/tontine"),
                        new NavigationContracts.DashboardTableRowDto("collectes", "Collectes", "Suivi des cotisations terrain", "Collecte", "Actif", "ok", "/tontine/collectes"),
                        new NavigationContracts.DashboardTableRowDto("livraisons", "Livraisons", "Préparation et remises", "Logistique", "Actif", "accent", "/tontine/livraisons")
                )
        );
        return ResponseEntity.ok(ResponseUtil.successResponse(ModuleDashboardAccess.restrictToCaller(dto, authentication)));
    }
}
