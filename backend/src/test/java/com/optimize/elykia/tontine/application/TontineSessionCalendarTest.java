package com.optimize.elykia.tontine.application;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TontineSessionCalendarTest {

    @Test
    void sessionFromJanuaryToNovemberCountsElevenMonths() {
        assertEquals(11, TontineSessionCalendar.inclusiveMonthCount(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 11, 30)));
        assertEquals(11, TontineSessionCalendar.remainingMonths(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 11, 30)));
    }

    @Test
    void remainingMonthsAreNotCappedAtTen() {
        assertEquals(18, TontineSessionCalendar.remainingMonths(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 1), LocalDate.of(2027, 6, 30)));
    }

    @Test
    void remainingMonthsAreZeroAfterSessionEnd() {
        assertEquals(0, TontineSessionCalendar.remainingMonths(
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 11, 30)));
    }
}
