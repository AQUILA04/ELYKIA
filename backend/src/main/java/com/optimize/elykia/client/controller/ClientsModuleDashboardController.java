package com.optimize.elykia.client.controller;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.client.repository.AccountRepository;
import com.optimize.elykia.client.repository.ClientRepository;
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

    private final ClientRepository clientRepository;
    private final AccountRepository accountRepository;

    @GetMapping("/dashboard")
    @PreAuthorize(MODULE_ACCESS)
    public ResponseEntity<Response> getDashboard(@RequestParam(defaultValue = "MONTH") String period,
            Authentication authentication
    ) {
        long clients = clientRepository.count();
        long accounts = accountRepository.count();

        NavigationContracts.ModuleDashboardDto dto = new NavigationContracts.ModuleDashboardDto(
                "clients",
                period,
                Instant.now().toString(),
                List.of(
                        new NavigationContracts.DashboardKpiDto("clients.total", "Clients", String.valueOf(clients), "Base clients enregistrée", "primary", "ROLE_CONSULT_CLIENT"),
                        new NavigationContracts.DashboardKpiDto("clients.accounts", "Comptes clients", String.valueOf(accounts), "Comptes actifs et historiques", "accent", "ROLE_ACCOUNT")
                ),
                List.of(),
                "Portefeuille clients",
                List.of(
                        new NavigationContracts.DashboardPanelRowDto("Clients enregistrés", String.valueOf(clients), 100, "primary"),
                        new NavigationContracts.DashboardPanelRowDto("Comptes associés", String.valueOf(accounts), clients > 0 ? (int) Math.min(100, (accounts * 100) / clients) : 0, "accent")
                ),
                "Accès rapides Clients & Services en ligne",
                List.of("Fonctionnalité", "Portée", "Statut"),
                List.of(
                        new NavigationContracts.DashboardTableRowDto("clients", "Fichier clients", "Consultation, création et relais portefeuille", "Référentiel", "Actif", "primary", "/client/list"),
                        new NavigationContracts.DashboardTableRowDto("orders", "Commandes", "Commandes terrain et espace client", "Flux", "Actif", "ok", "/orders"),
                        new NavigationContracts.DashboardTableRowDto("payments", "Paiements en ligne", "Déclarations Mobile Money", "Digital", "Actif", "accent", "/customer-payments")
                )
        );
        return ResponseEntity.ok(ResponseUtil.successResponse(ModuleDashboardAccess.restrictToCaller(dto, authentication)));
    }
}
