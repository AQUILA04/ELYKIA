package com.optimize.elykia.tontine.web;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.shared.navigation.DashboardPeriod;
import com.optimize.elykia.shared.navigation.ModuleDashboardAccess;
import com.optimize.elykia.shared.navigation.ModuleDashboardBuilder;
import com.optimize.elykia.shared.navigation.NavigationContracts;
import com.optimize.elykia.tontine.domain.TontineDeliveryConflictOutcome;
import com.optimize.elykia.tontine.domain.TontineSessionStatus;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineDeliveryConflictRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineSessionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;

/** Tableau de bord Tontine : sessions actives, membres actifs, doublons de livraison de la période. */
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

    private static final String CONSULT = "ROLE_CONSULT_TONTINE";
    private static final String CONFLICTS = "ROLE_DEL_TONTINE";

    private final TontineSessionRepository sessionRepository;
    private final TontineMemberRepository memberRepository;
    private final TontineDeliveryConflictRepository conflictRepository;

    @GetMapping("/dashboard")
    @PreAuthorize(MODULE_ACCESS)
    public ResponseEntity<Response> getDashboard(
            @RequestParam(defaultValue = "MONTH") String period,
            Authentication authentication
    ) {
        DashboardPeriod dashboardPeriod = DashboardPeriod.parse(period);
        LocalDateTime since = dashboardPeriod.startDateTime(ModuleDashboardBuilder.today());

        long activeSessions = sessionRepository.countByStatus(TontineSessionStatus.ACTIVE);
        long activeMembers = memberRepository.countByTontineSession_StatusAndState(TontineSessionStatus.ACTIVE, State.ENABLED);
        long conflicts = conflictRepository.countByFirstSeenAtGreaterThanEqual(since);
        long rejected = conflictRepository.countByOutcomeAndFirstSeenAtGreaterThanEqual(TontineDeliveryConflictOutcome.REJECTED, since);

        NavigationContracts.ModuleDashboardDto dto = ModuleDashboardBuilder.forModule("tontine", dashboardPeriod)
                .kpi("sessions", "Sessions actives", ModuleDashboardBuilder.count(activeSessions),
                        "Annuelles et supplémentaires", "primary", CONSULT)
                .kpi("members", "Membres actifs", ModuleDashboardBuilder.count(activeMembers),
                        "Dans les sessions actives", "accent", CONSULT)
                .kpi("conflicts", "Doublons " + dashboardPeriod.label(), ModuleDashboardBuilder.count(conflicts),
                        "Livraisons reçues deux fois", conflicts > 0 ? "late" : "ok", CONFLICTS)
                .kpi("rejected", "Doublons rejetés", ModuleDashboardBuilder.count(rejected),
                        "À vérifier avec les commerciaux", rejected > 0 ? "late" : "ok", CONFLICTS)
                .attentionIfAny("conflicts", NavigationContracts.AttentionSeverity.LATE,
                        "Livraisons rejetées en doublon",
                        rejected + " livraison(s) rejetée(s) " + dashboardPeriod.label() + ".",
                        rejected, "/tontine/doublons", "Examiner")
                .panel("Doublons " + dashboardPeriod.label())
                .panelRow("Fusionnés", conflicts - rejected, conflicts, "ok")
                .panelRow("Rejetés", rejected, conflicts, "late")
                .table("Accès rapides")
                .link("sessions", "Sessions & membres", "Sessions annuelles et supplémentaires", "/tontine")
                .link("collectes", "Collectes", "Cotisations collectées sur le terrain", "/tontine/collectes")
                .link("livraisons", "Livraisons", "Préparation et remise des lots", "/tontine/livraisons")
                .link("doublons", "Doublons", "Journal des livraisons en double", "/tontine/doublons")
                .build();
        return ResponseEntity.ok(ResponseUtil.successResponse(ModuleDashboardAccess.restrictToCaller(dto, authentication)));
    }
}
