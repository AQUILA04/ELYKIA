package com.optimize.elykia.finance.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.finance.domain.FiscalYear;
import com.optimize.elykia.finance.domain.FiscalYearAgencyClosure;
import com.optimize.elykia.finance.domain.FiscalYearCheck;
import com.optimize.elykia.finance.domain.FiscalYearCheckCode;
import com.optimize.elykia.finance.domain.FiscalYearStatus;
import com.optimize.elykia.finance.domain.NonWorkingDay;
import com.optimize.elykia.finance.infrastructure.persistence.CashGapRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceManagerRemittanceRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceMonthClosureRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FiscalYearAgencyClosureRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FiscalYearCheckRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FiscalYearRepository;
import com.optimize.elykia.finance.infrastructure.persistence.NonWorkingDayRepository;
import com.optimize.elykia.finance.web.dto.FiscalYearViews;
import com.optimize.elykia.organization.domain.Agency;
import com.optimize.elykia.organization.infrastructure.persistence.AgencyRepository;
import com.optimize.elykia.shared.time.FixedClocks;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FiscalYearServiceTest {

    @Mock private FiscalYearRepository years;
    @Mock private FiscalYearAgencyClosureRepository closures;
    @Mock private FiscalYearCheckRepository confirmations;
    @Mock private NonWorkingDayRepository nonWorkingDays;
    @Mock private FinanceMonthClosureRepository months;
    @Mock private CashGapRepository gaps;
    @Mock private FinanceManagerRemittanceRepository remittances;
    @Mock private AgencyRepository agencies;
    @Mock private UserService users;

    @Test
    void theLastWorkingDaySkipsSundaysAndHolidays() {
        NonWorkingDay holiday = new NonWorkingDay();
        holiday.setDate(LocalDate.of(2028, 12, 30));
        holiday.setLabel("Pont");
        when(nonWorkingDays.findByDateBetweenOrderByDateAsc(any(), any())).thenReturn(List.of(holiday));

        // 31/12/2028 est un dimanche, le 30 est férié : on remonte au vendredi 29.
        assertEquals(LocalDate.of(2028, 12, 29), at(LocalDate.of(2028, 12, 1)).lastWorkingDay(2028));
    }

    @Test
    void theStatusFollowsTheCalendarUntilTheYearIsClosed() {
        oneAgency();

        assertEquals(FiscalYearStatus.UPCOMING, at(LocalDate.of(2026, 12, 17)).overview(2027).status());
        assertEquals(FiscalYearStatus.OPEN, at(LocalDate.of(2027, 6, 1)).overview(2027).status());
        assertEquals(FiscalYearStatus.PREPARING, at(LocalDate.of(2027, 12, 1)).overview(2027).status());
        assertEquals(FiscalYearStatus.CLOSING, at(LocalDate.of(2028, 1, 5)).overview(2027).status());
    }

    @Test
    void the2026ExerciseIsNotAvailable() {
        assertThrows(CustomValidationException.class, () -> at(LocalDate.of(2027, 1, 5)).overview(2026));
    }

    @Test
    void anAgencyCannotCloseWhileAMonthIsStillOpen() {
        oneAgency();
        allConfirmed();
        when(months.existsByAgencyIdAndMonthStartAndStatus(eq(4L), any(), any())).thenReturn(false);

        CustomValidationException error = assertThrows(CustomValidationException.class,
                () -> at(LocalDate.of(2028, 1, 5)).closeAgency(2027, 4L));

        assertTrue(error.getMessage().contains("0 mois clos sur 12"));
        verify(closures, never()).save(any());
    }

    @Test
    void anAgencyClosesOnceEveryBlockingPointPasses() {
        oneAgency();
        allConfirmed();
        when(months.existsByAgencyIdAndMonthStartAndStatus(eq(4L), any(), any())).thenReturn(true);

        at(LocalDate.of(2028, 1, 5)).closeAgency(2027, 4L);

        ArgumentCaptor<FiscalYearAgencyClosure> saved = ArgumentCaptor.forClass(FiscalYearAgencyClosure.class);
        verify(closures).save(saved.capture());
        assertEquals(2027, saved.getValue().getYear());
        assertEquals(LocalDateTime.of(2028, 1, 5, 12, 0).toLocalDate(), saved.getValue().getClosedAt().toLocalDate());
    }

    @Test
    void theCompanyWaitsForEveryAgency() {
        oneAgency();

        CustomValidationException error = assertThrows(CustomValidationException.class,
                () -> at(LocalDate.of(2028, 1, 5)).closeCompany(2027));

        assertTrue(error.getMessage().contains("1 agence(s)"));
        verify(years, never()).save(any(FiscalYear.class));
    }

    @Test
    void reopeningNeedsAReason() {
        oneAgency();

        assertThrows(CustomValidationException.class,
                () -> at(LocalDate.of(2028, 1, 5)).reopenAgency(2027, 4L, " "));
    }

    @Test
    void theYearToTreatIsTheOldestOneNotClosed() {
        when(years.existsByYearAndClosedAtIsNotNull(2027)).thenReturn(true);

        FiscalYearViews.Years result = at(LocalDate.of(2029, 2, 1)).years();

        assertEquals(List.of(2027, 2028, 2029), result.years());
        assertEquals(2028, result.current());
    }

    private void oneAgency() {
        Agency agency = new Agency();
        agency.setId(4L);
        agency.setName("Lomé");
        when(agencies.findAllByActiveTrue()).thenReturn(List.of(agency));
        when(years.findByYear(2027)).thenReturn(Optional.empty());
    }

    private void allConfirmed() {
        List<FiscalYearCheck> confirmed = Arrays.stream(FiscalYearCheckCode.values()).map(code -> {
            FiscalYearCheck check = new FiscalYearCheck();
            check.setCode(code);
            check.setConfirmedBy("ges");
            return check;
        }).toList();
        when(confirmations.findByYearAndAgencyId(2027, 4L)).thenReturn(confirmed);
    }

    private FiscalYearService at(LocalDate today) {
        return new FiscalYearService(years, closures, confirmations, nonWorkingDays, months, gaps, remittances,
                agencies, users, FixedClocks.at(today));
    }
}
