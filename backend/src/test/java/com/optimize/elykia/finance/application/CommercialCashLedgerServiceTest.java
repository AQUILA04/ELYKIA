package com.optimize.elykia.finance.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.finance.api.CommercialCashLedgerCommand;
import com.optimize.elykia.finance.domain.CommercialCashCategory;
import com.optimize.elykia.finance.domain.CommercialCashDay;
import com.optimize.elykia.finance.domain.CommercialCashDayState;
import com.optimize.elykia.finance.domain.CommercialCashEntry;
import com.optimize.elykia.finance.infrastructure.persistence.CommercialCashDayRepository;
import com.optimize.elykia.finance.infrastructure.persistence.CommercialCashEntryRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CommercialCashLedgerServiceTest {

    @Mock private CommercialCashEntryRepository entries;
    @Mock private CommercialCashDayRepository days;
    @Mock private FinanceDayService financeDays;

    private final LocalDate day = LocalDate.of(2026, 12, 1);

    @Test
    void recordSumsTheDayAndIsIdempotent() {
        when(entries.existsByIdempotencyKey("credit-collection:REC-1")).thenReturn(false, true);
        when(entries.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(entries.sumAmount("COM005", day)).thenReturn(new BigDecimal("318.00"));
        when(days.findByCommercialUsernameAndBusinessDate("COM005", day)).thenReturn(Optional.empty());
        when(days.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service().record(command("credit-collection:REC-1", new BigDecimal("318.00")));
        service().record(command("credit-collection:REC-1", new BigDecimal("318.00")));

        ArgumentCaptor<CommercialCashDay> saved = ArgumentCaptor.forClass(CommercialCashDay.class);
        verify(days).save(saved.capture());
        assertEquals(CommercialCashDayState.OPEN, saved.getValue().getState());
        assertEquals(new BigDecimal("318.00"), saved.getValue().getAmountDue());
        assertEquals(0, saved.getValue().getAmountDeposited().compareTo(BigDecimal.ZERO));
        verify(entries).saveAndFlush(any(CommercialCashEntry.class));
    }

    @Test
    void closedDayRejectsTheEntry() {
        when(entries.existsByIdempotencyKey("credit-collection:REC-2")).thenReturn(false);
        org.mockito.Mockito.doThrow(new CustomValidationException("Cette journée de caisse est close."))
                .when(financeDays).ensureWritable(1L, day);

        assertThrows(CustomValidationException.class,
                () -> service().record(command("credit-collection:REC-2", new BigDecimal("50.00"))));
        verify(entries, never()).saveAndFlush(any());
    }

    private CommercialCashLedgerService service() {
        return new CommercialCashLedgerService(entries, days, financeDays);
    }

    private CommercialCashLedgerCommand command(String key, BigDecimal amount) {
        return new CommercialCashLedgerCommand(
                1L, "COM005", day, CommercialCashCategory.CREDIT, amount,
                "CREDIT_COLLECTION", "REC", key, "COM005");
    }
}
