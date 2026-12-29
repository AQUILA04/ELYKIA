package com.optimize.elykia.reporting.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.elykia.client.enumeration.AccountStatus;
import com.optimize.elykia.client.repository.AccountRepository;
import com.optimize.elykia.finance.infrastructure.persistence.CommercialCreditBalanceRepository;
import com.optimize.elykia.payroll.api.PayrollReportingApi;
import com.optimize.elykia.sale.infrastructure.persistence.DebtDocumentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Synthèse de raccordement pour la clôture d'exercice annuel (Lot 6.3 — {@code year_end_closure.plan.md}).
 * <p>
 * Agrège en lecture seule les 4 points d'interface issus de la migration 2027 :
 * <ol>
 *   <li>Dettes du personnel &amp; encours avances/prêts paie ({@code CH-19}) ;</li>
 *   <li>Avoirs commerciaux imputables en fin d'exercice ou restituables en fin de contrat ({@code RG-40}) ;</li>
 *   <li>Soldes comptes clients incluant les surplus/reliquats de packs tontine ({@code CH-06 A}) ;</li>
 *   <li>Clients archivés isolés sans interférence sur l'historique comptable figé ({@code RG-09}).</li>
 * </ol>
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class YearEndClosureReadinessService {

    private final PayrollReportingApi payrollReportingApi;
    private final DebtDocumentRepository debtDocumentRepository;
    private final CommercialCreditBalanceRepository commercialCreditBalanceRepository;
    private final AccountRepository accountRepository;
    private final PilotageInsightsService pilotageInsightsService;

    public YearEndReadinessSnapshot snapshot(Long requestedAgencyId, boolean includePayroll) {
        Long scope = resolveAgencyScope(requestedAgencyId);

        // Sans droit de paie, les montants de paie ne sont pas lus, et non pas seulement masqués à l'écran.
        PayrollReportingApi.PayrollOutstandingSummary payrollOutstanding =
                includePayroll ? payrollReportingApi.outstanding(scope) : null;
        // DebtDocument n'a pas de colonne agency_id : l'agence est celle du compte du titulaire.
        BigDecimal openStaffDebts = money(scope == null
                ? debtDocumentRepository.sumOpenDebtRemaining()
                : debtDocumentRepository.sumOpenDebtRemainingByAgency(scope));
        BigDecimal commercialCreditBalances = nz(commercialCreditBalanceRepository.sumBalanceByAgency(scope));
        BigDecimal clientAccountsBalance = money(accountRepository.sumActiveAccountsBalanceByAgency(
                State.DELETED, AccountStatus.ACTIF, scope));

        PilotageInsightsService.ClientStatusInsights clientInsights =
                pilotageInsightsService.clientStatusInsights(scope);

        return new YearEndReadinessSnapshot(
                scope,
                openStaffDebts,
                payrollOutstanding == null ? null : payrollOutstanding.advancesAmount(),
                payrollOutstanding == null ? null : payrollOutstanding.loansRemainingAmount(),
                payrollOutstanding == null ? null : payrollOutstanding.totalOutstanding(),
                commercialCreditBalances,
                clientAccountsBalance,
                clientInsights.global().active(),
                clientInsights.global().dormant(),
                clientInsights.global().archived());
    }

    private static Long resolveAgencyScope(Long requested) {
        Long current = AgencyContext.getCurrentAgencyId();
        if (current != null) {
            if (requested != null && !current.equals(requested)) {
                throw new CustomValidationException("Accès refusé aux données d'une autre agence.");
            }
            return current;
        }
        return requested;
    }

    private static BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP) : v.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal money(double v) {
        return BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP);
    }

    public record YearEndReadinessSnapshot(
            Long agencyId,
            BigDecimal openStaffDebts,
            BigDecimal payrollAdvancesOutstanding,
            BigDecimal payrollLoansOutstanding,
            BigDecimal payrollTotalOutstanding,
            BigDecimal commercialCreditBalances,
            BigDecimal clientAccountsBalance,
            long activeClientsCount,
            long dormantClientsCount,
            long archivedClientsCount) {
    }
}
