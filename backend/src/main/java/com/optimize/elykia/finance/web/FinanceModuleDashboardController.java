package com.optimize.elykia.finance.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.finance.domain.AccountingDayStatus;
import com.optimize.elykia.finance.domain.DepositStatus;
import com.optimize.elykia.finance.infrastructure.persistence.AccountingDayRepository;
import com.optimize.elykia.finance.infrastructure.persistence.AgencyWeeklyDepositRepository;
import com.optimize.elykia.finance.infrastructure.persistence.CashDepositRepository;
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

import java.time.LocalDate;
import java.util.List;

/**
 * Tableau de bord Finance & Caisse : versements des commerciaux sur la période (montant et nombre),
 * journée comptable ouverte, dépôts d'agence en manque.
 */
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

    private static final String CASH = "ROLE_OPEN_CASH_DESK";
    private static final String AGENCY_DEPOSIT = "ROLE_CONSULT_AGENCY_DEPOSIT";

    private final CashDepositRepository cashDepositRepository;
    private final AgencyWeeklyDepositRepository agencyWeeklyDepositRepository;
    private final AccountingDayRepository accountingDayRepository;

    @GetMapping("/dashboard")
    @PreAuthorize(MODULE_ACCESS)
    public ResponseEntity<Response> getDashboard(
            @RequestParam(defaultValue = "MONTH") String period,
            Authentication authentication
    ) {
        DashboardPeriod dashboardPeriod = DashboardPeriod.parse(period);
        LocalDate today = ModuleDashboardBuilder.today();
        LocalDate start = dashboardPeriod.startDate(today);

        List<Object[]> totals = cashDepositRepository.sumTotals(start, today);
        Object[] row = totals.isEmpty() ? new Object[0] : totals.get(0);
        long depositCount = numberAt(row, 0).longValue();
        double depositAmount = numberAt(row, 1).doubleValue();
        boolean dayOpen = accountingDayRepository.existsByStatus(AccountingDayStatus.OPENED);
        long agencyDeposits = agencyWeeklyDepositRepository.countByCreatedDateGreaterThanEqual(start.atStartOfDay());
        long shortDeposits = agencyWeeklyDepositRepository.countByDepositStatusAndCreatedDateGreaterThanEqual(
                DepositStatus.MANQUE, start.atStartOfDay());

        NavigationContracts.ModuleDashboardDto dto = ModuleDashboardBuilder.forModule("finance", dashboardPeriod)
                .kpi("deposits-amount", "Versements " + dashboardPeriod.label(), ModuleDashboardBuilder.amount(depositAmount),
                        "Remis par les commerciaux", "primary", CASH)
                .kpi("deposits-count", "Nombre de versements", ModuleDashboardBuilder.count(depositCount),
                        "Hors lignes de rattrapage", "accent", CASH)
                .kpi("accounting-day", "Journée comptable", dayOpen ? "Ouverte" : "Fermée",
                        dayOpen ? "Les opérations sont possibles" : "Ouvrir la journée pour encaisser",
                        dayOpen ? "ok" : "late", CASH)
                .kpi("short-deposits", "Dépôts d'agence en manque", ModuleDashboardBuilder.count(shortDeposits),
                        "Sur " + agencyDeposits + " dépôt(s) " + dashboardPeriod.label(),
                        shortDeposits > 0 ? "late" : "ok", AGENCY_DEPOSIT)
                .attentionIfAny("short-deposits", NavigationContracts.AttentionSeverity.LATE, "Dépôts d'agence en manque",
                        shortDeposits + " dépôt(s) " + dashboardPeriod.label() + " présentent un manque.",
                        shortDeposits, "/deposit/list", "Voir les dépôts")
                .panel("Dépôts d'agence " + dashboardPeriod.label())
                .panelRow("En manque", shortDeposits, agencyDeposits, "late")
                .panelRow("Conformes ou en surplus", agencyDeposits - shortDeposits, agencyDeposits, "ok")
                .table("Accès rapides")
                .link("open", "Ouverture / Fermeture", "Sessions de caisse", "/cash-desk/open")
                .link("daily", "Opération journalière", "Encaissements et ventes comptant", "/cash-desk/daily-operation")
                .link("accounting-day", "Journée comptable", "Ouverture et clôture", "/accounting-day")
                .link("deposits", "Dépôts agence", "Remises hebdomadaires", "/deposit/list")
                .build();
        return ResponseEntity.ok(ResponseUtil.successResponse(ModuleDashboardAccess.restrictToCaller(dto, authentication)));
    }

    private static Number numberAt(Object[] row, int index) {
        if (row.length > index && row[index] instanceof Number number) {
            return number;
        }
        return 0;
    }
}
