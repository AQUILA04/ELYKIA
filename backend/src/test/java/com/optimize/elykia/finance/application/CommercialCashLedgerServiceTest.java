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
    @Mock private com.optimize.elykia.organization.infrastructure.persistence.AgencyRepository agencies;
    @Mock private com.optimize.common.securities.repository.UserAccountRepository userAccounts;

    private final LocalDate day = LocalDate.of(2026, 12, 1);

    @Test
    void recordSumsTheDayAndIsIdempotent() {
        when(financeDays.firstOpenDate(1L, day)).thenReturn(day);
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
    void closedDayMovesTheEntryToTheNextOpenDay() {
        LocalDate next = day.plusDays(1);
        when(entries.existsByIdempotencyKey("credit-collection:REC-2")).thenReturn(false);
        when(financeDays.firstOpenDate(1L, day)).thenReturn(next);
        when(entries.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(entries.sumAmount("COM005", next)).thenReturn(new BigDecimal("50.00"));
        when(days.findByCommercialUsernameAndBusinessDate("COM005", next)).thenReturn(Optional.empty());
        when(days.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service().record(command("credit-collection:REC-2", new BigDecimal("50.00")));

        ArgumentCaptor<CommercialCashEntry> saved = ArgumentCaptor.forClass(CommercialCashEntry.class);
        verify(entries).saveAndFlush(saved.capture());
        assertEquals(next, saved.getValue().getBusinessDate());
        assertEquals(day, saved.getValue().getOriginalBusinessDate());
    }

    @Test
    void anIncompleteEntryIsRejected() {
        assertThrows(CustomValidationException.class, () -> service().record(new CommercialCashLedgerCommand(
                1L, " ", day, CommercialCashCategory.CREDIT, new BigDecimal("5.00"),
                "CREDIT_COLLECTION", "REC", "key", "COM005")));
        verify(entries, never()).saveAndFlush(any());
    }

    @Test
    void aMissingAgencyIsFoundFromTheCommercialHistory() {
        CommercialCashDay known = new CommercialCashDay();
        known.setAgencyId(3L);
        when(days.findFirstByCommercialUsernameOrderByBusinessDateDesc("COM005")).thenReturn(Optional.of(known));
        when(entries.existsByIdempotencyKey("k")).thenReturn(false);
        when(financeDays.firstOpenDate(3L, day)).thenReturn(day);
        when(entries.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(entries.sumAmount("COM005", day)).thenReturn(new BigDecimal("5.00"));
        when(days.findByCommercialUsernameAndBusinessDate("COM005", day)).thenReturn(Optional.empty());
        when(days.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service().record(new CommercialCashLedgerCommand(
                null, "COM005", day, CommercialCashCategory.CREDIT, new BigDecimal("5.00"),
                "CREDIT_COLLECTION", "REC", "k", "COM005"));

        ArgumentCaptor<CommercialCashEntry> saved = ArgumentCaptor.forClass(CommercialCashEntry.class);
        verify(entries).saveAndFlush(saved.capture());
        assertEquals(3L, saved.getValue().getAgencyId());
    }

    @Test
    void aMissingAgencyWithoutHistoryIsRefusedLoudly() {
        when(days.findFirstByCommercialUsernameOrderByBusinessDateDesc("COM009")).thenReturn(Optional.empty());
        when(userAccounts.findByUsername("COM009")).thenReturn(Optional.empty());
        when(agencies.findAll()).thenReturn(java.util.List.of(
                new com.optimize.elykia.organization.domain.Agency(), new com.optimize.elykia.organization.domain.Agency()));
        assertThrows(CustomValidationException.class, () -> service().record(new CommercialCashLedgerCommand(
                null, "COM009", day, CommercialCashCategory.CREDIT, new BigDecimal("5.00"),
                "CREDIT_COLLECTION", "REC", "k2", "COM009")));
    }

    @Test
    void aMissingAgencyUsesTheCommercialCurrentAgency() {
        com.optimize.common.securities.models.UserAccount account = new com.optimize.common.securities.models.UserAccount();
        account.setCurrentAgencyId(1L);
        when(days.findFirstByCommercialUsernameOrderByBusinessDateDesc("COM009")).thenReturn(Optional.empty());
        when(userAccounts.findByUsername("COM009")).thenReturn(Optional.of(account));
        when(entries.existsByIdempotencyKey("k3")).thenReturn(false);
        when(financeDays.firstOpenDate(1L, day)).thenReturn(day);
        when(entries.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(entries.sumAmount("COM009", day)).thenReturn(new BigDecimal("5.00"));
        when(days.findByCommercialUsernameAndBusinessDate("COM009", day)).thenReturn(Optional.empty());
        when(days.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service().record(new CommercialCashLedgerCommand(
                null, "COM009", day, CommercialCashCategory.CREDIT, new BigDecimal("5.00"),
                "CREDIT_COLLECTION", "REC", "k3", "COM009"));

        ArgumentCaptor<CommercialCashEntry> saved = ArgumentCaptor.forClass(CommercialCashEntry.class);
        verify(entries).saveAndFlush(saved.capture());
        assertEquals(1L, saved.getValue().getAgencyId());
    }

    private CommercialCashLedgerService service() {
        return new CommercialCashLedgerService(entries, days, financeDays, agencies, userAccounts);
    }

    private CommercialCashLedgerCommand command(String key, BigDecimal amount) {
        return new CommercialCashLedgerCommand(
                1L, "COM005", day, CommercialCashCategory.CREDIT, amount,
                "CREDIT_COLLECTION", "REC", key, "COM005");
    }
}
