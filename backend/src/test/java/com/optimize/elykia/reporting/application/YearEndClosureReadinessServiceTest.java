package com.optimize.elykia.reporting.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.elykia.client.enumeration.AccountStatus;
import com.optimize.elykia.client.repository.AccountRepository;
import com.optimize.elykia.finance.infrastructure.persistence.CommercialCreditBalanceRepository;
import com.optimize.elykia.payroll.api.PayrollReportingApi;
import com.optimize.elykia.sale.infrastructure.persistence.DebtDocumentRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class YearEndClosureReadinessServiceTest {

    @Mock
    private PayrollReportingApi payrollReportingApi;
    @Mock
    private DebtDocumentRepository debtDocumentRepository;
    @Mock
    private CommercialCreditBalanceRepository commercialCreditBalanceRepository;
    @Mock
    private AccountRepository accountRepository;
    @Mock
    private PilotageInsightsService pilotageInsightsService;

    private YearEndClosureReadinessService service;

    @BeforeEach
    void setUp() {
        AgencyContext.clear();
        service = new YearEndClosureReadinessService(
                payrollReportingApi,
                debtDocumentRepository,
                commercialCreditBalanceRepository,
                accountRepository,
                pilotageInsightsService);
    }

    @AfterEach
    void tearDown() {
        AgencyContext.clear();
    }

    @Test
    void snapshotAggregatesAllFourYearEndInterfacesUnscoped() {
        when(payrollReportingApi.outstanding(null)).thenReturn(
                new PayrollReportingApi.PayrollOutstandingSummary(
                        2, new BigDecimal("50000"), 1, new BigDecimal("120000"), new BigDecimal("170000")));
        when(debtDocumentRepository.sumOpenDebtRemaining()).thenReturn(85000.0);
        when(commercialCreditBalanceRepository.sumBalanceByAgency(null)).thenReturn(new BigDecimal("35000"));
        when(accountRepository.sumActiveAccountsBalanceByAgency(State.DELETED, AccountStatus.ACTIF, null))
                .thenReturn(420000.0);
        when(pilotageInsightsService.clientStatusInsights(null)).thenReturn(
                new PilotageInsightsService.ClientStatusInsights(
                        new PilotageInsightsService.CommercialClientStatus("TOTAL", 120, 30, 15, 2, 167, 60, 40.0),
                        List.of()));

        YearEndClosureReadinessService.YearEndReadinessSnapshot snap = service.snapshot(null, true);
        assertThat(snap.openStaffDebts()).isEqualByComparingTo("85000.00");
        assertThat(snap.payrollTotalOutstanding()).isEqualByComparingTo("170000");
        assertThat(snap.commercialCreditBalances()).isEqualByComparingTo("35000.00");
        assertThat(snap.clientAccountsBalance()).isEqualByComparingTo("420000.00");
        assertThat(snap.activeClientsCount()).isEqualTo(120);
        assertThat(snap.archivedClientsCount()).isEqualTo(15);
    }

    @Test
    void snapshotScopesDebtsToTheAgencyAndBlocksForeignAgency() {
        AgencyContext.setCurrentAgencyId(10L);
        when(payrollReportingApi.outstanding(10L)).thenReturn(
                new PayrollReportingApi.PayrollOutstandingSummary(
                        0, BigDecimal.ZERO, 1, new BigDecimal("40000"), new BigDecimal("40000")));
        when(commercialCreditBalanceRepository.sumBalanceByAgency(10L)).thenReturn(new BigDecimal("10000"));
        when(accountRepository.sumActiveAccountsBalanceByAgency(State.DELETED, AccountStatus.ACTIF, 10L))
                .thenReturn(95000.0);
        when(pilotageInsightsService.clientStatusInsights(10L)).thenReturn(
                new PilotageInsightsService.ClientStatusInsights(
                        new PilotageInsightsService.CommercialClientStatus("TOTAL", 50, 5, 4, 0, 59, 25, 45.45),
                        List.of()));

        when(debtDocumentRepository.sumOpenDebtRemainingByAgency(10L)).thenReturn(12000.0);

        YearEndClosureReadinessService.YearEndReadinessSnapshot snap = service.snapshot(null, true);
        assertThat(snap.agencyId()).isEqualTo(10L);
        assertThat(snap.openStaffDebts()).isEqualByComparingTo("12000.00");
        assertThat(snap.clientAccountsBalance()).isEqualByComparingTo("95000.00");

        assertThatThrownBy(() -> service.snapshot(99L, true))
                .isInstanceOf(CustomValidationException.class);
    }

    @Test
    void snapshotWithoutPayrollRightNeverReadsPayrollAmounts() {
        AgencyContext.setCurrentAgencyId(10L);
        when(debtDocumentRepository.sumOpenDebtRemainingByAgency(10L)).thenReturn(0.0);
        when(commercialCreditBalanceRepository.sumBalanceByAgency(10L)).thenReturn(BigDecimal.ZERO);
        when(accountRepository.sumActiveAccountsBalanceByAgency(State.DELETED, AccountStatus.ACTIF, 10L))
                .thenReturn(0.0);
        when(pilotageInsightsService.clientStatusInsights(10L)).thenReturn(
                new PilotageInsightsService.ClientStatusInsights(
                        new PilotageInsightsService.CommercialClientStatus("TOTAL", 0, 0, 0, 0, 0, 0, 0.0),
                        List.of()));

        YearEndClosureReadinessService.YearEndReadinessSnapshot snap = service.snapshot(null, false);

        assertThat(snap.payrollAdvancesOutstanding()).isNull();
        assertThat(snap.payrollLoansOutstanding()).isNull();
        assertThat(snap.payrollTotalOutstanding()).isNull();
        org.mockito.Mockito.verifyNoInteractions(payrollReportingApi);
    }
}
