package com.optimize.elykia.payroll.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.elykia.payroll.api.PayrollReportingApi;
import com.optimize.elykia.payroll.domain.PayrollAdvanceStatus;
import com.optimize.elykia.payroll.domain.PayrollLoanStatus;
import com.optimize.elykia.payroll.domain.PayrollRun;
import com.optimize.elykia.payroll.domain.PayrollRunStatus;
import com.optimize.elykia.payroll.domain.PayrollSalaryAdvance;
import com.optimize.elykia.payroll.domain.PayrollStaffLoan;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollDailyEarningRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollRunRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollSalaryAdvanceRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollStaffLoanRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PayrollReportingServiceTest {

    @Mock
    private PayrollRunRepository runRepository;
    @Mock
    private PayrollSalaryAdvanceRepository advanceRepository;
    @Mock
    private PayrollStaffLoanRepository loanRepository;
    @Mock
    private PayrollDailyEarningRepository dailyEarningRepository;

    private PayrollReportingService service;

    @BeforeEach
    void setUp() {
        AgencyContext.clear();
        service = new PayrollReportingService(runRepository, advanceRepository, loanRepository, dailyEarningRepository);
    }

    @AfterEach
    void tearDown() {
        AgencyContext.clear();
    }

    @Test
    void ledgerAggregatesRunsAndFiltersByAgency() {
        PayrollRun r1 = new PayrollRun();
        r1.setId(1L);
        r1.setReference("PAIE-2026-12-A1");
        r1.setAgencyId(10L);
        r1.setStatus(PayrollRunStatus.PARTIALLY_PAID);
        r1.setStaffCount(5);
        r1.setTotalGross(new BigDecimal("500000"));
        r1.setTotalDeductions(new BigDecimal("50000"));
        r1.setTotalNet(new BigDecimal("450000"));
        r1.setTotalPaid(new BigDecimal("300000"));

        PayrollRun r2 = new PayrollRun();
        r2.setId(2L);
        r2.setReference("PAIE-2026-12-A2");
        r2.setAgencyId(20L);
        r2.setStatus(PayrollRunStatus.PAID);
        r2.setStaffCount(3);
        r2.setTotalGross(new BigDecimal("300000"));
        r2.setTotalDeductions(BigDecimal.ZERO);
        r2.setTotalNet(new BigDecimal("300000"));
        r2.setTotalPaid(new BigDecimal("300000"));

        when(runRepository.findByPayrollMonthOrderByIdDesc("2026-12")).thenReturn(List.of(r1, r2));

        PayrollReportingApi.PayrollLedgerSummary all = service.ledger("2026-12", null);
        assertThat(all.runCount()).isEqualTo(2);
        assertThat(all.staffCount()).isEqualTo(8);
        assertThat(all.totalNet()).isEqualByComparingTo("750000");
        assertThat(all.remainingToPay()).isEqualByComparingTo("150000");

        PayrollReportingApi.PayrollLedgerSummary scoped = service.ledger("2026-12", 10L);
        assertThat(scoped.runCount()).isEqualTo(1);
        assertThat(scoped.totalGross()).isEqualByComparingTo("500000");
        assertThat(scoped.remainingToPay()).isEqualByComparingTo("150000");
    }

    @Test
    void outstandingAggregatesAdvancesAndActiveLoans() {
        PayrollSalaryAdvance adv = new PayrollSalaryAdvance();
        adv.setAmount(new BigDecimal("25000"));
        adv.setStatus(PayrollAdvanceStatus.DISBURSED);

        PayrollStaffLoan loan = new PayrollStaffLoan();
        loan.setRemainingAmount(new BigDecimal("120000"));
        loan.setStatus(PayrollLoanStatus.ACTIVE);

        when(advanceRepository.findOutstanding(any(), eq(10L))).thenReturn(List.of(adv));
        when(loanRepository.findByStatusAndAgency(PayrollLoanStatus.ACTIVE, 10L)).thenReturn(List.of(loan));

        PayrollReportingApi.PayrollOutstandingSummary summary = service.outstanding(10L);
        assertThat(summary.advancesCount()).isEqualTo(1);
        assertThat(summary.advancesAmount()).isEqualByComparingTo("25000");
        assertThat(summary.loansCount()).isEqualTo(1);
        assertThat(summary.loansRemainingAmount()).isEqualByComparingTo("120000");
        assertThat(summary.totalOutstanding()).isEqualByComparingTo("145000");
    }

    @Test
    void variableCostByCommercialMapsAggregatesAndRejectsForeignAgency() {
        LocalDate from = LocalDate.of(2026, 12, 1);
        LocalDate to = LocalDate.of(2026, 12, 15);
        when(dailyEarningRepository.sumVariableByCommercial(from, to, 10L))
                .thenReturn(List.<Object[]>of(new Object[]{"kofi", 12L, new BigDecimal("42500.5")}));

        AgencyContext.setCurrentAgencyId(10L);
        List<PayrollReportingApi.AgentVariableCost> costs = service.variableCostByCommercial(from, to, null);
        assertThat(costs).hasSize(1);
        assertThat(costs.getFirst().commercialUsername()).isEqualTo("kofi");
        assertThat(costs.getFirst().daysCount()).isEqualTo(12);
        assertThat(costs.getFirst().variableCost()).isEqualByComparingTo("42500.50");

        assertThatThrownBy(() -> service.variableCostByCommercial(from, to, 99L))
                .isInstanceOf(CustomValidationException.class);
    }
}
