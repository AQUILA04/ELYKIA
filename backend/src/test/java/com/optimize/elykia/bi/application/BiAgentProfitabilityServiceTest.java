package com.optimize.elykia.bi.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.elykia.bi.infrastructure.persistence.BiCreditQueryRepository;
import com.optimize.elykia.payroll.api.PayrollReportingApi;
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
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BiAgentProfitabilityServiceTest {

    @Mock
    private BiCreditQueryRepository creditQueryRepository;
    @Mock
    private PayrollReportingApi payrollReportingApi;

    private BiAgentProfitabilityService service;

    @BeforeEach
    void setUp() {
        AgencyContext.clear();
        service = new BiAgentProfitabilityService(creditQueryRepository, payrollReportingApi);
    }

    @AfterEach
    void tearDown() {
        AgencyContext.clear();
    }

    @Test
    void rankingSortsByNetContributionAndComputesMarginToCostRatio() {
        LocalDate from = LocalDate.of(2026, 12, 1);
        LocalDate to = LocalDate.of(2026, 12, 15);

        when(creditQueryRepository.sumSalesByAgent(from, to, null)).thenReturn(List.of(
                new Object[]{"kofi", 500000.0, 120000.0},
                new Object[]{"ama", 800000.0, 200000.0}));
        when(creditQueryRepository.sumCollectionsByAgent(from, to, null)).thenReturn(List.of(
                new Object[]{"kofi", 450000.0},
                new Object[]{"ama", 700000.0}));
        when(payrollReportingApi.variableCostByCommercial(from, to, null)).thenReturn(List.of(
                new PayrollReportingApi.AgentVariableCost("Kofi", 6, new BigDecimal("20000.00")),
                new PayrollReportingApi.AgentVariableCost("kofi", 4, new BigDecimal("10000.00")),
                new PayrollReportingApi.AgentVariableCost("ama", 12, new BigDecimal("50000.00"))
        ));

        List<BiAgentProfitabilityService.AgentProfitability> ranking = service.ranking(from, to, null);
        assertThat(ranking).hasSize(2);
        assertThat(ranking.get(0).rank()).isEqualTo(1);
        assertThat(ranking.get(0).commercialUsername()).isEqualTo("ama");
        assertThat(ranking.get(0).salesAmount()).isEqualByComparingTo("800000.00");
        assertThat(ranking.get(0).collectedAmount()).isEqualByComparingTo("700000.00");
        assertThat(ranking.get(0).netContribution()).isEqualByComparingTo("150000.00");
        assertThat(ranking.get(0).marginToCostRatio()).isEqualByComparingTo("4.00");
        assertThat(ranking.get(1).commercialUsername()).isEqualTo("kofi");
        assertThat(ranking.get(1).variableCost()).isEqualByComparingTo("30000.00");
        assertThat(ranking.get(1).netContribution()).isEqualByComparingTo("90000.00");
    }

    @Test
    void agencyScopeKeepsSellersWithoutVariablePayAndValidatesDates() {
        LocalDate from = LocalDate.of(2026, 12, 1);
        LocalDate to = LocalDate.of(2026, 12, 15);

        when(creditQueryRepository.sumSalesByAgent(from, to, 10L)).thenReturn(List.<Object[]>of(
                new Object[]{"sans_commission", 300000.0, 90000.0}));
        when(creditQueryRepository.sumCollectionsByAgent(from, to, 10L)).thenReturn(List.of());
        when(payrollReportingApi.variableCostByCommercial(from, to, 10L)).thenReturn(List.of());

        List<BiAgentProfitabilityService.AgentProfitability> scoped = service.ranking(from, to, 10L);
        assertThat(scoped).extracting(BiAgentProfitabilityService.AgentProfitability::commercialUsername)
                .containsExactly("sans_commission");
        assertThat(scoped.get(0).variableCost()).isNull();
        assertThat(scoped.get(0).netContribution()).isNull();
        assertThat(scoped.get(0).marginToCostRatio()).isNull();

        assertThatThrownBy(() -> service.ranking(to, from, null))
                .isInstanceOf(CustomValidationException.class);
    }
}
