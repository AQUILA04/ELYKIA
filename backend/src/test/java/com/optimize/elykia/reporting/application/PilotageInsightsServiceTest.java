package com.optimize.elykia.reporting.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.elykia.client.enumeration.ClientActivationStatus;
import com.optimize.elykia.client.repository.ClientRepository;
import com.optimize.elykia.organization.domain.StaffContract;
import com.optimize.elykia.organization.domain.StaffMember;
import com.optimize.elykia.organization.infrastructure.persistence.StaffContractRepository;
import com.optimize.elykia.organization.infrastructure.persistence.StaffMemberRepository;
import com.optimize.elykia.tontine.application.TontinePackTrackingAndDeliveryService;
import com.optimize.elykia.tontine.web.dto.TontinePackDtos;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PilotageInsightsServiceTest {

    @Mock
    private ClientRepository clientRepository;
    @Mock
    private StaffContractRepository staffContractRepository;
    @Mock
    private StaffMemberRepository staffMemberRepository;
    @Mock
    private TontinePackTrackingAndDeliveryService packTrackingService;

    private PilotageInsightsService service;
    private Clock fixedClock;

    @BeforeEach
    void setUp() {
        AgencyContext.clear();
        fixedClock = Clock.fixed(Instant.parse("2026-12-15T10:00:00Z"), ZoneOffset.UTC);
        service = new PilotageInsightsService(
                clientRepository, staffContractRepository, staffMemberRepository, packTrackingService, fixedClock);
    }

    @AfterEach
    void tearDown() {
        AgencyContext.clear();
    }

    @Test
    void clientStatusInsightsComputesCountersAndRenewalRatePerCommercial() {
        when(clientRepository.countByActivationStatusGrouped(eq(null), any())).thenReturn(List.of(
                new Object[]{1L, "kofi", ClientActivationStatus.ACTIVE, 80L, 40L},
                new Object[]{1L, "kofi", ClientActivationStatus.DORMANT, 20L, 0L},
                new Object[]{1L, "kofi", ClientActivationStatus.ARCHIVED, 10L, 0L},
                new Object[]{2L, "ama", ClientActivationStatus.ACTIVE, 30L, 15L},
                new Object[]{2L, "ama", ClientActivationStatus.PENDING, 5L, 0L}
        ));

        PilotageInsightsService.ClientStatusInsights insights = service.clientStatusInsights(null);
        assertThat(insights.global().active()).isEqualTo(110);
        assertThat(insights.global().dormant()).isEqualTo(20);
        assertThat(insights.global().archived()).isEqualTo(10);
        assertThat(insights.global().pending()).isEqualTo(5);
        assertThat(insights.global().renewedThisCycle()).isEqualTo(55);
        assertThat(insights.perCommercial()).hasSize(2);
        assertThat(insights.perCommercial().getFirst().commercialUsername()).isEqualTo("kofi");
        // 40 renouvelés / (40 renouvelés + 20 dormants) : les créations du cycle ne comptent pas.
        assertThat(insights.perCommercial().getFirst().renewalRatePercent()).isEqualTo(66.67);
    }

    @Test
    void packSummaryDelegatesWithoutDoubleCounting() {
        TontinePackDtos.PackDashboardView view = new TontinePackDtos.PackDashboardView(
                7L, 3, 2, 10, 5, 4, 4, 2,
                new BigDecimal("250000"), new BigDecimal("15000"), new BigDecimal("60000"), List.of());
        AgencyContext.setCurrentAgencyId(10L);
        when(packTrackingService.buildDashboard(7L, 10L, true)).thenReturn(view);

        TontinePackDtos.PackDashboardView result = service.packSummary(7L, true);
        assertThat(result.totalPackCommittedRevenue()).isEqualByComparingTo("250000");
        assertThat(result.packEnrolledMembers()).isEqualTo(10);
        verify(packTrackingService).buildDashboard(7L, 10L, true);
    }

    @Test
    void contractScheduleReturnsUpcomingEndAndProbationDeadlinesWithinHorizon() {
        StaffContract c1 = new StaffContract();
        c1.setId(1L);
        c1.setContractNumber("CTR-001");
        c1.setStaffMemberId(100L);
        c1.setAgencyId(10L);
        c1.setEndDate(LocalDate.of(2027, 1, 10));
        c1.setProbationEndDate(LocalDate.of(2026, 12, 25));

        StaffContract c2 = new StaffContract();
        c2.setId(2L);
        c2.setContractNumber("CTR-002");
        c2.setStaffMemberId(101L);
        c2.setAgencyId(20L);
        c2.setEndDate(LocalDate.of(2027, 1, 5));

        StaffMember m1 = new StaffMember();
        m1.setId(100L);
        m1.setFullName("Kofi Mensah");

        when(staffContractRepository.findActiveWithAlertableDates()).thenReturn(List.of(c1, c2));
        when(staffMemberRepository.findAllById(List.of(100L))).thenReturn(List.of(m1));

        List<PilotageInsightsService.ContractDeadline> deadlines = service.contractSchedule(60, 10L);
        assertThat(deadlines).hasSize(2);
        assertThat(deadlines.get(0).kind()).isEqualTo("PROBATION_END");
        assertThat(deadlines.get(0).daysLeft()).isEqualTo(10);
        assertThat(deadlines.get(1).kind()).isEqualTo("CONTRACT_END");
        assertThat(deadlines.get(1).staffFullName()).isEqualTo("Kofi Mensah");

        assertThatThrownBy(() -> service.contractSchedule(0, null))
                .isInstanceOf(CustomValidationException.class);
    }
}
