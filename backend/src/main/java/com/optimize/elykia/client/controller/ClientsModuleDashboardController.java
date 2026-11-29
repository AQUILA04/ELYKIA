package com.optimize.elykia.client.controller;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.client.repository.ClientRepository;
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

    @GetMapping("/dashboard")
    @PreAuthorize(MODULE_ACCESS)
    public ResponseEntity<Response> getDashboard(
            @RequestParam(defaultValue = "MONTH") String period,
            Authentication authentication
    ) {
        DashboardPeriod dashboardPeriod = DashboardPeriod.parse(period);
        long active = clientRepository.countByState(State.ENABLED);
        long newClients = clientRepository.countByStateAndCreatedDateGreaterThanEqual(
                State.ENABLED, dashboardPeriod.startDateTime(ModuleDashboardBuilder.today()));
        long withCredit = clientRepository.countByStateAndCreditInProgressTrue(State.ENABLED);

        NavigationContracts.ModuleDashboardDto dto = ModuleDashboardBuilder.forModule("clients", dashboardPeriod)
                .kpi("active", "Clients actifs", ModuleDashboardBuilder.count(active),
                        "Fichier clients", "primary", CONSULT)
                .kpi("new", "Nouveaux clients", ModuleDashboardBuilder.count(newClients),
                        "Créés " + dashboardPeriod.label(), "accent", CONSULT)
                .kpi("with-credit", "Avec un crédit en cours", ModuleDashboardBuilder.count(withCredit),
                        ModuleDashboardBuilder.ratio(withCredit, active) + " % des clients actifs", "ok", CONSULT)
                .panel("Fichier clients")
                .panelRow("Avec un crédit en cours", withCredit, active, "primary")
                .panelRow("Nouveaux " + dashboardPeriod.label(), newClients, active, "accent")
                .table("Accès rapides")
                .link("clients", "Clients", "Consultation, création et affectation", "/client/list")
                .link("orders", "Commandes", "Commandes terrain et espace client", "/orders")
                .link("registrations", "Inscriptions", "Inscriptions en ligne à valider", "/client-registrations")
                .link("payments", "Paiements en ligne", "Déclarations Mobile Money", "/customer-payments")
                .build();
        return ResponseEntity.ok(ResponseUtil.successResponse(ModuleDashboardAccess.restrictToCaller(dto, authentication)));
    }
}
