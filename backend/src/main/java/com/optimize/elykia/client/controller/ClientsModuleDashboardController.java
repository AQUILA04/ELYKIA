package com.optimize.elykia.client.controller;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.client.enumeration.ClientActivationStatus;
import com.optimize.elykia.client.repository.ClientRenewalAnomalyRepository;
import com.optimize.elykia.client.repository.ClientRepository;
import com.optimize.elykia.client.service.ClientValidationRulesService;
import com.optimize.elykia.shared.navigation.DashboardPeriod;
import com.optimize.elykia.shared.navigation.ModuleDashboardAccess;
import com.optimize.elykia.shared.navigation.ModuleDashboardBuilder;
import com.optimize.elykia.shared.navigation.NavigationContracts;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Tableau de bord Clients & Services en ligne : clients actifs, nouveaux clients de la période,
 * clients avec un crédit en cours. Les commandes en attente arrivent par les points d'attention.
 */
@RestController
@RequestMapping("/api/v1/clients")
@RequiredArgsConstructor
public class ClientsModuleDashboardController {

    /** Mêmes permissions que les fonctionnalités du module dans le registre frontend (app-modules.registry.ts). */
    static final String MODULE_ACCESS = "hasAnyAuthority("
            + "'ROLE_ACCOUNT',"
            + "'ROLE_ADMIN',"
            + "'ROLE_CONSULT_CLIENT',"
            + "'ROLE_CONSULT_ORDER',"
            + "'ROLE_EDIT_ACCOUNT',"
            + "'ROLE_EDIT_CLIENT',"
            + "'ROLE_EDIT_ORDER',"
            + "'ROLE_GESTIONNAIRE',"
            + "'ROLE_VALIDATE_CLIENT_REGISTRATION')";

    private static final String CONSULT = "ROLE_CONSULT_CLIENT";

    private final ClientRepository clientRepository;
    private final ClientRenewalAnomalyRepository renewalAnomalyRepository;
    private final ClientValidationRulesService validationRulesService;

    @GetMapping("/dashboard")
    @PreAuthorize(MODULE_ACCESS)
    public ResponseEntity<Response> getDashboard(
            @RequestParam(defaultValue = "MONTH") String period,
            Authentication authentication
    ) {
        DashboardPeriod dashboardPeriod = DashboardPeriod.parse(period);
        // RG-39 : « actifs » = strictement l'état ACTIVE (les dormants et archivés ne comptent plus).
        int cycleYear = validationRulesService.getOrDefaultConfig().getActiveCycleYear();
        long active = clientRepository.countByActivationStatusAndStateNot(
                ClientActivationStatus.ACTIVE, State.DELETED);
        long renewed = clientRepository.countByActivationStatusAndActiveCycleYearAndLastRenewedAtIsNotNullAndStateNot(
                ClientActivationStatus.ACTIVE, cycleYear, State.DELETED);
        long createdInCycle = clientRepository.countByActivationStatusAndActiveCycleYearAndLastRenewedAtIsNullAndStateNot(
                ClientActivationStatus.ACTIVE, cycleYear, State.DELETED);
        long dormant = clientRepository.countByActivationStatusAndStateNot(
                ClientActivationStatus.DORMANT, State.DELETED);
        long archived = clientRepository.countByActivationStatusAndStateNot(
                ClientActivationStatus.ARCHIVED, State.DELETED);
        long anomalies = renewalAnomalyRepository.count();
        java.util.List<Object[]> weeklyRenewals = clientRepository.countRenewalsSinceGroupedByUser(
                ModuleDashboardBuilder.today().minusDays(6).atStartOfDay());
        long weeklyRenewalsTotal = weeklyRenewals.stream()
                .mapToLong(row -> row[1] instanceof Number n ? n.longValue() : 0L)
                .sum();
        long newClients = clientRepository.countByStateAndCreatedDateGreaterThanEqual(
                State.ENABLED, dashboardPeriod.startDateTime(ModuleDashboardBuilder.today()));
        long withCredit = clientRepository.countByActivationStatusAndCreditInProgressTrueAndStateNot(
                ClientActivationStatus.ACTIVE, State.DELETED);

        ModuleDashboardBuilder builder = ModuleDashboardBuilder.forModule("clients", dashboardPeriod)
                .kpi("active", "Clients actifs", ModuleDashboardBuilder.count(active),
                        "Fichier clients", "primary", CONSULT)
                .kpi("new", "Nouveaux clients", ModuleDashboardBuilder.count(newClients),
                        "Créés " + dashboardPeriod.label(), "accent", CONSULT)
                .kpi("dormant", "Clients dormants", ModuleDashboardBuilder.count(dormant),
                        "À renouveler ou à archiver", "accent", CONSULT)
                .kpi("archived", "Clients archivés", ModuleDashboardBuilder.count(archived),
                        "Hors des listes de terrain", "primary", CONSULT)
                .kpi("with-credit", "Avec un crédit en cours", ModuleDashboardBuilder.count(withCredit),
                        ModuleDashboardBuilder.ratio(withCredit, active) + " % des clients actifs", "ok", CONSULT)
                .panel("Fichier clients")
                .panelRow("Avec un crédit en cours", withCredit, active, "primary")
                .panelRow("Nouveaux " + dashboardPeriod.label(), newClients, active, "accent")
                .panelRow("Actifs renouvelés", renewed, active, "primary")
                .panelRow("Actifs créés dans le cycle", createdInCycle, active, "accent")
                .panelRow("Renouvellements (7 jours)", weeklyRenewalsTotal, Math.max(active, 1), "primary")
                .panelRow("Anomalies de renouvellement hors ligne", anomalies, Math.max(anomalies, 1), "accent");

        for (int i = 0; i < Math.min(weeklyRenewals.size(), 5); i++) {
            Object[] row = weeklyRenewals.get(i);
            String user = row[0] != null && !String.valueOf(row[0]).isBlank()
                    ? String.valueOf(row[0]) : "Inconnu";
            long count = row[1] instanceof Number n ? n.longValue() : 0L;
            builder.panelRow("Renouvellements 7 j. · " + user, count, Math.max(weeklyRenewalsTotal, 1), "accent");
        }

        builder.table("Accès rapides")
                .link("clients", "Clients", "Consultation, création et affectation", "/client/list");
        if (canArchive(authentication)) {
            builder.link("archive", "Archivage des dormants",
                    "Prévisualisation et archivage par agence", "/client/archive");
        }
        NavigationContracts.ModuleDashboardDto dto = builder
                .link("orders", "Commandes", "Commandes terrain et espace client", "/orders")
                .link("registrations", "Inscriptions", "Inscriptions en ligne à valider", "/client-registrations")
                .link("payments", "Paiements en ligne", "Déclarations Mobile Money", "/customer-payments")
                .build();
        return ResponseEntity.ok(ResponseUtil.successResponse(ModuleDashboardAccess.restrictToCaller(dto, authentication)));
    }

    private static boolean canArchive(Authentication authentication) {
        if (authentication == null) {
            return false;
        }
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            String name = authority.getAuthority();
            if ("ROLE_CLIENT_ARCHIVE_DORMANT".equals(name) || "ROLE_ADMIN".equals(name)) {
                return true;
            }
        }
        return false;
    }
}
