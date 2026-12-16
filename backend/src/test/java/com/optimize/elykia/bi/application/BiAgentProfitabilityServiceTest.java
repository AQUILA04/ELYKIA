package com.optimize.elykia.bi.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.elykia.bi.domain.CommercialPerformance;
import com.optimize.elykia.bi.infrastructure.persistence.CommercialPerformanceRepository;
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
    private CommercialPerformanceRepository performanceRepository;
    @Mock
    private PayrollReportingApi payrollReportingApi;

    private BiAgentProfitabilityService service;

    @BeforeEach
    void setUp() {
        AgencyContext.clear();
        service = new BiAgentProfitabilityService(performanceRepository, payrollReportingApi);
    }

    @AfterEach
    void tearDown() {
        AgencyContext.clear();
    }

    @Test
    void rankingSortsByNetContributionAndComputesMarginToCostRatio() {
        LocalDate from = LocalDate.of(2026, 12, 1);
        LocalDate to = LocalDate.of(2026, 12, 15);

        CommercialPerformance p1 = new CommercialPerformance();
        p1.setCommercialUsername("kofi");
        p1.setTotalSalesAmount(500000.0);
        p1.setTotalCollected(450000.0);
        p1.setTotalProfit(120000.0);

        CommercialPerformance p2 = new CommercialPerformance();
        p2.setCommercialUsername("ama");
        p2.setTotalSalesAmount(800000.0);
        p2.setTotalCollected(700000.0);
        p2.setTotalProfit(200000.0);

        when(performanceRepository.findTopPerformersByPeriod(from, to)).thenReturn(List.of(p1, p2));
        when(payrollReportingApi.variableCostByCommercial(from, to, null)).thenReturn(List.of(
                new PayrollReportingApi.AgentVariableCost("kofi", 10, new BigDecimal("30000.00")),
                new PayrollReportingApi.AgentVariableCost("ama", 12, new BigDecimal("50000.00"))
        ));

        List<BiAgentProfitabilityService.AgentProfitability> ranking = service.ranking(from, to, null);
        assertThat(ranking).hasSize(2);
        assertThat(ranking.get(0).rank()).isEqualTo(1);
        assertThat(ranking.get(0).commercialUsername()).isEqualTo("ama");
        assertThat(ranking.get(0).netContribution()).isEqualByComparingTo("150000.00");
        assertThat(ranking.get(0).marginToCostRatio()).isEqualByComparingTo("4.00");
        assertThat(ranking.get(1).rank()).isEqualTo(2);
        assertThat(ranking.get(1).commercialUsername()).isEqualTo("kofi");
        assertThat(ranking.get(1).netContribution()).isEqualByComparingTo("90000.00");
    }

    @Test
    void rankingRespectsAgencyScopeAndValidatesDates() {
        LocalDate from = LocalDate.of(2026, 12, 1);
        LocalDate to = LocalDate.of(2026, 12, 15);

        CommercialPerformance p1 = new CommercialPerformance();
        p1.setCommercialUsername("kofi");
        p1.setTotalProfit(100000.0);
        CommercialPerformance pOther = new CommercialPerformance();
        pOther.setCommercialUsername("other_agency_user");
        pOther.setTotalProfit(900000.0);

        when(performanceRepository.findTopPerformersByPeriod(from, to)).thenReturn(List.of(p1, pOther));
        when(payrollReportingApi.variableCostByCommercial(from, to, 10L)).thenReturn(List.of(
                new PayrollReportingApi.AgentVariableCost("kofi", 5, new BigDecimal("20000.00"))
        ));

        List<BiAgentProfitabilityService.AgentProfitability> scoped = service.ranking(from, to, 10L);
        assertThat(scoped).extracting(BiAgentProfitabilityService.AgentProfitability::commercialUsername)
                .containsExactly("kofi");

        assertThatThrownBy(() -> service.ranking(to, from, null))
                .isInstanceOf(CustomValidationException.class);
    }
}
