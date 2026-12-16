package com.optimize.elykia.payroll.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Lecture agrégée de la paie pour le pilotage (modules {@code reporting} et {@code bi}).
 * <p>
 * Contrat de lecture seule : aucune écriture, aucun détail nominatif de bulletin. Les appelants doivent
 * eux-mêmes restreindre l'accès aux permissions paie (confidentialité des salaires).
 */
public interface PayrollReportingApi {

    /** Livre de paie consolidé d'un mois ({@code yyyy-MM}), éventuellement limité à une agence. */
    PayrollLedgerSummary ledger(String payrollMonth, Long agencyId);

    /** Encours des avances sur salaire et prêts au personnel. */
    PayrollOutstandingSummary outstanding(Long agencyId);

    /** Coût variable (commissions nettes) par identifiant commercial sur la période, bornes incluses. */
    List<AgentVariableCost> variableCostByCommercial(LocalDate from, LocalDate to, Long agencyId);

    record PayrollLedgerRun(
            Long runId,
            String reference,
            Long agencyId,
            String status,
            int staffCount,
            BigDecimal totalGross,
            BigDecimal totalDeductions,
            BigDecimal totalNet,
            BigDecimal totalPaid) {
    }

    record PayrollLedgerSummary(
            String payrollMonth,
            int runCount,
            int staffCount,
            BigDecimal totalGross,
            BigDecimal totalDeductions,
            BigDecimal totalNet,
            BigDecimal totalPaid,
            BigDecimal remainingToPay,
            List<PayrollLedgerRun> runs) {
    }

    record PayrollOutstandingSummary(
            int advancesCount,
            BigDecimal advancesAmount,
            int loansCount,
            BigDecimal loansRemainingAmount,
            BigDecimal totalOutstanding) {
    }

    record AgentVariableCost(String commercialUsername, int daysCount, BigDecimal variableCost) {
    }
}
