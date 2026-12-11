package com.optimize.elykia.core.service.tontine;

import com.optimize.common.entities.exception.CustomValidationException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TontineDeliveryDatesTest {

    private final LocalDate today = LocalDate.of(2026, 12, 11);

    @Test
    void orderDateIsRequiredAndCannotBeInThePast() {
        CustomValidationException missing = assertThrows(CustomValidationException.class,
                () -> TontineDeliveryDates.requireOrderDate(null, today));
        assertTrue(missing.getMessage().contains("obligatoire"));

        CustomValidationException past = assertThrows(CustomValidationException.class,
                () -> TontineDeliveryDates.requireOrderDate(today.minusDays(1), today));
        assertTrue(past.getMessage().contains("passé"));

        TontineDeliveryDates.requireOrderDate(today, today);
        TontineDeliveryDates.requireOrderDate(today.plusDays(2), today);
    }

    @Test
    void handoverIsOnlyAllowedOnThePlannedDay() {
        CustomValidationException missing = assertThrows(CustomValidationException.class,
                () -> TontineDeliveryDates.requireHandoverDay(null, today));
        assertTrue(missing.getMessage().contains("n'a pas de date"));

        CustomValidationException future = assertThrows(CustomValidationException.class,
                () -> TontineDeliveryDates.requireHandoverDay(today.plusDays(1), today));
        assertTrue(future.getMessage().contains("12/12/2026"));

        CustomValidationException past = assertThrows(CustomValidationException.class,
                () -> TontineDeliveryDates.requireHandoverDay(today.minusDays(1), today));
        assertTrue(past.getMessage().contains("passée"));

        TontineDeliveryDates.requireHandoverDay(today, today);
    }

    @Test
    void collectionDayKeepsAPastOperationDateAndIgnoresTheFuture() {
        assertEquals(today, TontineDeliveryDates.collectionDay(null, today));
        assertEquals(today.minusDays(1),
                TontineDeliveryDates.collectionDay(LocalDateTime.of(2026, 12, 10, 18, 0), today));
        assertEquals(today,
                TontineDeliveryDates.collectionDay(LocalDateTime.of(2026, 12, 12, 8, 0), today));
    }
}
