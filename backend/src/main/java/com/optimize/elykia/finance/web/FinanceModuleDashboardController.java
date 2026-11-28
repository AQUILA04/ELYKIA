package com.optimize.elykia.finance.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.finance.infrastructure.persistence.AccountingDayRepository;
import com.optimize.elykia.finance.infrastructure.persistence.AgencyWeeklyDepositRepository;
import com.optimize.elykia.finance.infrastructure.persistence.CashDepositRepository;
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
@RequestMapping("/api/v1/finance")
@RequiredArgsConstructor
public class FinanceModuleDashboardController {

    /** Mêmes permissions que les fonctionnalités du module dans le registre frontend (app-modules.registry.ts). */
    static final String MODULE_ACCESS = "hasAnyAuthority("
            + "'ROLE_ADMIN',"
            + "'ROLE_CASH_REGISTER_MANAGE',"
            + "'ROLE_CASH_REGISTER_SALE',"
            + "'ROLE_CLOSE_ACCOUNTING_DAY',"
            + "'ROLE_CLOSE_CASH_DESK',"
            + "'ROLE_CONSULT_AGENCY_DEPOSIT',"
            + "'ROLE_CONSULT_AGENCY_REPORT',"
            + "'ROLE_EDIT_AGENCY_DEPOSIT',"
            + "'ROLE_EDIT_AGENCY_REPORT',"
            + "'ROLE_GESTIONNAIRE',"
            + "'ROLE_OPEN_ACCOUNTING_DAY',"
            + "'ROLE_OPEN_CASH_DESK',"
            + "'ROLE_REPORT')";

    private final CashDepositRepository cashDepositRepository;
    private final AgencyWeeklyDepositRepository agencyWeeklyDepositRepository;
    private final AccountingDayRepository accountingDayRepository;

    @GetMapping("/dashboard")
    @PreAuthorize(MODULE_ACCESS)
    public ResponseEntity<Response> getDashboard(@RequestParam(defaultValue = "MONTH") String period,
            Authentication authentication
    ) {
        long cashDeposits = cashDepositRepository.count();
        long agencyDeposits = agencyWeeklyDepositRepository.count();
        long accountingDays = accountingDayRepository.count();

        NavigationContracts.ModuleDashboardDto dto = new NavigationContracts.ModuleDashboardDto(
                "finance",
                period,
                Instant.now().toString(),
                List.of(
                        new NavigationContracts.DashboardKpiDto("finance.deposits", "Versements caisse", String.valueOf(cashDeposits), "Enregistrés au secrétariat", "primary", "ROLE_OPEN_CASH_DESK"),
                        new NavigationContracts.DashboardKpiDto("finance.agency-deposits", "Dépôts agence", String.valueOf(agencyDeposits), "Remises hebdomadaires", "accent", "ROLE_CONSULT_AGENCY_DEPOSIT"),
                        new NavigationContracts.DashboardKpiDto("finance.days", "Journées comptables", String.valueOf(accountingDays), "Historique clôturé & actif", "ok", "ROLE_OPEN_CASH_DESK")
                ),
                List.of(),
                "Activité de trésorerie",
                List.of(
                        new NavigationContracts.DashboardPanelRowDto("Versements commerciaux", String.valueOf(cashDeposits), 100, "primary"),
                        new NavigationContracts.DashboardPanelRowDto("Dépôts agence", String.valueOf(agencyDeposits), cashDeposits > 0 ? (int) Math.min(100, (agencyDeposits * 100) / cashDeposits) : 0, "ok")
                ),
                "Accès rapides Finance & Caisse",
                List.of("Fonctionnalité", "Description", "Statut"),
                List.of(
                        new NavigationContracts.DashboardTableRowDto("open", "Ouverture / Fermeture caisse", "Gestion des sessions de caisse", "Caisse", "Actif", "primary", "/cash-desk/open"),
                        new NavigationContracts.DashboardTableRowDto("daily", "Opération journalière", "Encaissements et ventes comptant", "Caisse", "Actif", "ok", "/cash-desk/daily-operation"),
                        new NavigationContracts.DashboardTableRowDto("expense", "Dépenses", "Suivi des charges opérationnelles", "Trésorerie", "Actif", "accent", "/expense")
                )
        );
        return ResponseEntity.ok(ResponseUtil.successResponse(ModuleDashboardAccess.restrictToCaller(dto, authentication)));
    }
}
