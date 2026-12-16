package com.optimize.elykia.payroll.application;

import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.elykia.payroll.api.PayrollReportingApi;
import com.optimize.elykia.payroll.domain.PayrollAdvanceStatus;
import com.optimize.elykia.payroll.domain.PayrollLoanStatus;
import com.optimize.elykia.payroll.domain.PayrollRun;
import com.optimize.elykia.payroll.domain.PayrollSalaryAdvance;
import com.optimize.elykia.payroll.domain.PayrollStaffLoan;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollDailyEarningRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollRunRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollSalaryAdvanceRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollStaffLoanRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;

/**
 * Agrégations de paie en lecture seule pour le pilotage. Le cloisonnement par agence est appliqué ici :
 * un utilisateur rattaché à une agence ne peut lire que celle-ci.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PayrollReportingService implements PayrollReportingApi {

    private static final EnumSet<PayrollAdvanceStatus> OUTSTANDING_ADVANCES =
            EnumSet.of(PayrollAdvanceStatus.APPROVED, PayrollAdvanceStatus.DISBURSED);

    private final PayrollRunRepository runRepository;
    private final PayrollSalaryAdvanceRepository advanceRepository;
    private final PayrollStaffLoanRepository loanRepository;
    private final PayrollDailyEarningRepository dailyEarningRepository;

    @Override
    public PayrollLedgerSummary ledger(String payrollMonth, Long agencyId) {
        Long scope = scopeAgency(agencyId);
        List<PayrollRun> runs = runRepository.findByPayrollMonthOrderByIdDesc(payrollMonth).stream()
                .filter(r -> scope == null || scope.equals(r.getAgencyId()))
                .toList();
        BigDecimal gross = BigDecimal.ZERO;
        BigDecimal deductions = BigDecimal.ZERO;
        BigDecimal net = BigDecimal.ZERO;
        BigDecimal paid = BigDecimal.ZERO;
        int staff = 0;
        for (PayrollRun r : runs) {
            gross = gross.add(nz(r.getTotalGross()));
            deductions = deductions.add(nz(r.getTotalDeductions()));
            net = net.add(nz(r.getTotalNet()));
            paid = paid.add(nz(r.getTotalPaid()));
            staff += r.getStaffCount();
        }
        List<PayrollLedgerRun> lines = runs.stream()
                .map(r -> new PayrollLedgerRun(r.getId(), r.getReference(), r.getAgencyId(),
                        r.getStatus().name(), r.getStaffCount(), nz(r.getTotalGross()),
                        nz(r.getTotalDeductions()), nz(r.getTotalNet()), nz(r.getTotalPaid())))
                .toList();
        BigDecimal remaining = net.subtract(paid).max(BigDecimal.ZERO);
        return new PayrollLedgerSummary(payrollMonth, runs.size(), staff, gross, deductions, net, paid,
                remaining, lines);
    }

    @Override
    public PayrollOutstandingSummary outstanding(Long agencyId) {
        Long scope = scopeAgency(agencyId);
        List<PayrollSalaryAdvance> advances = advanceRepository.findOutstanding(OUTSTANDING_ADVANCES, scope);
        List<PayrollStaffLoan> loans = loanRepository.findByStatusAndAgency(PayrollLoanStatus.ACTIVE, scope);
        BigDecimal advancesAmount = advances.stream()
                .map(a -> nz(a.getAmount())).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal loansAmount = loans.stream()
                .map(l -> nz(l.getRemainingAmount())).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new PayrollOutstandingSummary(advances.size(), advancesAmount, loans.size(), loansAmount,
                advancesAmount.add(loansAmount));
    }

    @Override
    public List<AgentVariableCost> variableCostByCommercial(LocalDate from, LocalDate to, Long agencyId) {
        Long scope = scopeAgency(agencyId);
        return dailyEarningRepository.sumVariableByCommercial(from, to, scope).stream()
                .map(row -> new AgentVariableCost(
                        (String) row[0],
                        ((Number) row[1]).intValue(),
                        ((BigDecimal) row[2]).setScale(2, RoundingMode.HALF_UP)))
                .toList();
    }

    private static Long scopeAgency(Long requested) {
        Long current = AgencyContext.getCurrentAgencyId();
        if (current != null) {
            if (requested != null && !current.equals(requested)) {
                throw new com.optimize.common.entities.exception.CustomValidationException(
                        "Accès refusé aux données d'une autre agence.");
            }
            return current;
        }
        return requested;
    }

    private static BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }
}
