package com.optimize.elykia.tontine.application;

import com.optimize.elykia.organization.domain.Agency;
import com.optimize.elykia.organization.infrastructure.persistence.AgencyRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TontineSessionSchedulerTest {

    private final TontineService tontineService = mock(TontineService.class);
    private final AgencyRepository agencies = mock(AgencyRepository.class);
    private final TontineSessionScheduler scheduler = new TontineSessionScheduler(
            mock(TontineSessionClosureService.class), tontineService, agencies,
            Clock.fixed(Instant.parse("2028-01-01T00:05:00Z"), ZoneOffset.UTC));

    @Test
    void createsTheCurrentYearSessionOfEveryActiveAgency() {
        Agency first = mock(Agency.class);
        Agency second = mock(Agency.class);
        when(first.getId()).thenReturn(1L);
        when(second.getId()).thenReturn(2L);
        when(agencies.findAllByActiveTrue()).thenReturn(List.of(first, second));
        when(tontineService.ensureAnnualSession(1L, 2028)).thenThrow(new IllegalStateException("agence en défaut"));
        ReflectionTestUtils.setField(scheduler, "autoCreate", true);

        scheduler.createAnnualSessions();

        // Une agence en échec n'empêche pas les suivantes.
        verify(tontineService).ensureAnnualSession(2L, 2028);
    }

    @Test
    void createsASharedSessionWhenNoAgencyExists() {
        when(agencies.findAllByActiveTrue()).thenReturn(List.of());
        ReflectionTestUtils.setField(scheduler, "autoCreate", true);

        scheduler.createAnnualSessions();

        verify(tontineService).ensureAnnualSession((Long) null, 2028);
    }
}
