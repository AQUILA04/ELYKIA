package com.optimize.elykia.finance.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.finance.api.RmCashRemittanceCommand;
import com.optimize.elykia.finance.domain.CommercialCashDay;
import com.optimize.elykia.finance.domain.FinanceDeposit;
import com.optimize.elykia.finance.domain.TreasuryAccountKind;
import com.optimize.elykia.finance.domain.TreasuryMovement;
import com.optimize.elykia.finance.domain.TreasuryMovementNature;
import com.optimize.elykia.finance.infrastructure.persistence.CommercialCashDayRepository;
import com.optimize.elykia.finance.infrastructure.persistence.CommercialCashEntryRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDepositAllocationRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDepositRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FiscalDocumentNumbers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RmCashRemittanceServiceTest {

    @Mock private TreasuryLedgerService treasury;
    @Mock private FinanceDepositRepository deposits;
    @Mock private FinanceDepositAllocationRepository allocations;
    @Mock private CommercialCashDayRepository days;
    @Mock private CommercialCashEntryRepository entries;
    @Mock private FiscalDocumentNumbers documentNumbers;
    @Mock private FinanceDayService financeDays;

    private RmCashRemittanceService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-30T10:00:00Z"), ZoneOffset.UTC);
        service = new RmCashRemittanceService(
                treasury, deposits, allocations, days, entries, documentNumbers, financeDays, clock);
    }

    @Test
    void receivedCashEntersGuichetOnceAndSettlesEachCommercialDue() {
        LocalDate day = LocalDate.of(2026, 12, 30);
        when(financeDays.firstOpenDate(1L, day)).thenReturn(day);
        when(treasury.accountId(1L, TreasuryAccountKind.GUICHET)).thenReturn(9L);
        TreasuryMovement movement = new TreasuryMovement();
        movement.setId(44L);
        when(treasury.post(eq(1L), eq(null), eq(9L), eq(new BigDecimal("25000.00")),
                eq(TreasuryMovementNature.RM_CASH_REMITTANCE), eq("RM_REMITTANCE"), eq("55"),
                eq(day), eq("REM-RM-1"), eq("Remise Chef de recouvrement"), eq("caisse01")))
                .thenReturn(movement);
        when(deposits.findByIdempotencyKey("rm-remittance:55:COM001")).thenReturn(Optional.empty());
        when(deposits.existsByAuthenticityCode(any())).thenReturn(false);
        when(deposits.saveAndFlush(any())).thenAnswer(inv -> {
            FinanceDeposit deposit = inv.getArgument(0);
            if (deposit.getId() == null) {
                deposit.setId(70L);
            }
            return deposit;
        });
        when(documentNumbers.next("VER", 1L, day, 6)).thenReturn(Optional.of("VER-000070"));
        CommercialCashDay cashDay = new CommercialCashDay();
        when(days.findByCommercialUsernameAndBusinessDate("COM001", day)).thenReturn(Optional.of(cashDay));
        when(entries.sumAmount("COM001", day)).thenReturn(new BigDecimal("25000.00"));
        when(allocations.sumAmount(eq("COM001"), eq(day), any())).thenReturn(new BigDecimal("25000.00"));

        service.receive(new RmCashRemittanceCommand(
                55L, 1L, "REM-RM-1", day, new BigDecimal("25000"), "caisse01",
                List.of(new RmCashRemittanceCommand.CommercialShare("COM001", day, new BigDecimal("25000")))));

        ArgumentCaptor<FinanceDeposit> captor = ArgumentCaptor.forClass(FinanceDeposit.class);
        verify(deposits, org.mockito.Mockito.atLeastOnce()).saveAndFlush(captor.capture());
        FinanceDeposit saved = captor.getAllValues().get(captor.getAllValues().size() - 1);
        assertThat(saved.getAmount()).isEqualByComparingTo("25000.00");
        assertThat(saved.getAllocations()).hasSize(1);
        assertThat(saved.getPayments()).hasSize(1);
        verify(days).save(cashDay);
    }

    @Test
    void zeroReceivedAmountIsRejectedBeforeAnyCashWrite() {
        assertThatThrownBy(() -> service.receive(new RmCashRemittanceCommand(
                55L, 1L, "REM-RM-1", LocalDate.of(2026, 12, 30), BigDecimal.ZERO, "caisse01", List.of())))
                .isInstanceOf(CustomValidationException.class);
        verify(treasury, never()).post(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void replayDoesNotCreateASecondCommercialDeposit() {
        LocalDate day = LocalDate.of(2026, 12, 30);
        when(financeDays.firstOpenDate(1L, day)).thenReturn(day);
        when(treasury.accountId(1L, TreasuryAccountKind.GUICHET)).thenReturn(9L);
        when(treasury.post(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(null);
        FinanceDeposit existing = new FinanceDeposit();
        existing.setId(70L);
        when(deposits.findByIdempotencyKey("rm-remittance:55:COM001")).thenReturn(Optional.of(existing));

        service.receive(new RmCashRemittanceCommand(
                55L, 1L, "REM-RM-1", day, new BigDecimal("25000"), "caisse01",
                List.of(new RmCashRemittanceCommand.CommercialShare("COM001", day, new BigDecimal("25000")))));

        verify(deposits, never()).saveAndFlush(any());
    }
}
