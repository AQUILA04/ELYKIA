package com.optimize.elykia.carnet.application;

import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.carnet.infrastructure.persistence.RecoveryFieldDayPlanRepository;
import com.optimize.elykia.carnet.infrastructure.persistence.RecoveryFieldVisitRepository;
import com.optimize.elykia.carnet.infrastructure.persistence.RecoveryManagerOperationRepository;
import com.optimize.elykia.carnet.infrastructure.persistence.RecoveryPaymentPromiseRepository;
import com.optimize.elykia.carnet.web.dto.RecoveryAnalyticsDtos.AgingSummaryView;
import com.optimize.elykia.sale.application.CreditLateService;
import com.optimize.elykia.sale.domain.LateType;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import com.optimize.elykia.sale.web.dto.CreditLateDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RecoveryAnalyticsServiceTest {

    @Mock private CreditLateService creditLateService;
    @Mock private CreditRepository creditRepository;
    @Mock private CarnetEcartDecisionService ecartService;
    @Mock private RecoveryPaymentPromiseRepository promiseRepository;
    @Mock private RecoveryFieldDayPlanRepository planRepository;
    @Mock private RecoveryFieldVisitRepository visitRepository;
    @Mock private RecoveryManagerOperationRepository operationRepository;
    @Mock private UserService userService;

    private RecoveryAnalyticsService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-30T10:00:00Z"), ZoneOffset.UTC);
        service = new RecoveryAnalyticsService(
                creditLateService, creditRepository, ecartService, promiseRepository,
                planRepository, visitRepository, operationRepository, userService, new ObjectMapper(), clock);
    }

    @Test
    void getAgingSummary_groupsLateCreditsIntoFiveBuckets() {
        CreditLateDTO c1 = CreditLateDTO.builder()
                .lateType(LateType.DELAI)
                .lateDaysDelai(5)
                .totalAmountRemaining(10000.0)
                .build();

        CreditLateDTO c2 = CreditLateDTO.builder()
                .lateType(LateType.DELAI)
                .lateDaysDelai(45)
                .totalAmountRemaining(30000.0)
                .build();

        CreditLateDTO c3 = CreditLateDTO.builder()
                .lateType(LateType.DELAI)
                .lateDaysDelai(120)
                .totalAmountRemaining(60000.0)
                .build();

        when(creditLateService.getLateCredits(null, null, null)).thenReturn(List.of(c1, c2, c3));

        AgingSummaryView summary = service.getAgingSummary(null, null);

        assertThat(summary.totalCreditsCount()).isEqualTo(3);
        assertThat(summary.totalRemainingAmount()).isEqualByComparingTo("100000.00");
        assertThat(summary.buckets()).hasSize(5);
        assertThat(summary.buckets().get(0).creditsCount()).isEqualTo(1);
        assertThat(summary.buckets().get(0).sharePercent()).isEqualTo(10.0);
        assertThat(summary.buckets().get(2).creditsCount()).isEqualTo(1);
        assertThat(summary.buckets().get(4).creditsCount()).isEqualTo(1);
        assertThat(summary.buckets().get(4).sharePercent()).isEqualTo(60.0);
    }
}
