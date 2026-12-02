package com.optimize.elykia.finance.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.common.securities.service.ParameterService;
import com.optimize.elykia.finance.domain.FinanceDeposit;
import com.optimize.elykia.finance.domain.FinanceDepositPayment;
import com.optimize.elykia.finance.domain.FinancePaymentMode;
import com.optimize.elykia.finance.domain.TreasuryAccount;
import com.optimize.elykia.finance.domain.TreasuryAccountKind;
import com.optimize.elykia.finance.domain.TreasuryMovement;
import com.optimize.elykia.finance.domain.TreasuryMovementNature;
import com.optimize.elykia.finance.infrastructure.persistence.CashCountRepository;
import com.optimize.elykia.finance.infrastructure.persistence.TreasuryAccountRepository;
import com.optimize.elykia.finance.infrastructure.persistence.TreasuryMovementRepository;
import com.optimize.elykia.finance.web.dto.BillLineRequest;
import com.optimize.elykia.finance.web.dto.CashCountRequest;
import com.optimize.elykia.finance.web.dto.TreasuryAccountView;
import com.optimize.elykia.finance.web.dto.TreasuryTransferRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TreasuryLedgerServiceTest {

    @Mock private TreasuryAccountRepository accounts;
    @Mock private TreasuryMovementRepository movements;
    @Mock private CashCountRepository counts;
    @Mock private FinanceDayService financeDays;
    @Mock private ParameterService parameters;
    @Mock private UserService users;

    @AfterEach
    void clearAgency() {
        AgencyContext.clear();
    }

    @Test
    void bankDepositWithoutSlipIsRejected() {
        TreasuryTransferRequest request = new TreasuryTransferRequest(
                1L, 2L, new BigDecimal("1000"), "BANK_DEPOSIT", "  ", null);
        CustomValidationException error = assertThrows(CustomValidationException.class, () -> service().transfer(request));
        assertTrue(error.getMessage().contains("bordereau"));
    }

    @Test
    void bankDepositWithoutScanIsRejected() {
        TreasuryTransferRequest request = new TreasuryTransferRequest(
                1L, 2L, new BigDecimal("1000"), "BANK_DEPOSIT", "BRD-1", null);
        CustomValidationException error = assertThrows(CustomValidationException.class, () -> service().transfer(request));
        assertTrue(error.getMessage().contains("scan"));
    }

    @Test
    void guichetToSafeIsARemittanceNotATransfer() {
        AgencyContext.setCurrentAgencyId(4L);
        when(accounts.findByAgencyIdAndKind(any(), any())).thenReturn(Optional.of(account(9L, TreasuryAccountKind.COFFRE)));
        when(accounts.findById(1L)).thenReturn(Optional.of(account(1L, TreasuryAccountKind.GUICHET)));
        when(accounts.findById(2L)).thenReturn(Optional.of(account(2L, TreasuryAccountKind.COFFRE)));
        TreasuryTransferRequest request = new TreasuryTransferRequest(
                1L, 2L, new BigDecimal("500"), "TRANSFER", "DOC-1", null);
        CustomValidationException error = assertThrows(CustomValidationException.class, () -> service().transfer(request));
        assertTrue(error.getMessage().contains("remise"));
    }

    @Test
    void cashDepositEntersTheCounter() {
        TreasuryAccount guichet = account(1L, TreasuryAccountKind.GUICHET);
        when(accounts.findByAgencyIdAndKind(any(), any())).thenReturn(Optional.of(guichet));
        when(movements.saveAndFlush(any())).thenAnswer(invocation -> {
            TreasuryMovement movement = invocation.getArgument(0);
            movement.setId(15L);
            return movement;
        });
        FinanceDeposit deposit = new FinanceDeposit();
        deposit.setId(9L);
        deposit.setAgencyId(4L);
        deposit.setBusinessDate(LocalDate.of(2026, 12, 1));
        deposit.setReceivedBy("sec");
        FinanceDepositPayment payment = new FinanceDepositPayment();
        payment.setId(3L);
        payment.setMode(FinancePaymentMode.CASH);
        payment.setAmount(new BigDecimal("100.00"));
        deposit.getPayments().add(payment);

        service().postDeposit(deposit);

        ArgumentCaptor<TreasuryMovement> captured = ArgumentCaptor.forClass(TreasuryMovement.class);
        verify(movements).saveAndFlush(captured.capture());
        assertEquals(TreasuryMovementNature.COMMERCIAL_DEPOSIT, captured.getValue().getNature());
        assertEquals(1L, captured.getValue().getToAccountId());
        assertEquals(15L, deposit.getTreasuryMovementId());
    }

    @Test
    void countGapWithoutNoteIsRejected() {
        AgencyContext.setCurrentAgencyId(4L);
        when(accounts.findByAgencyIdAndKind(any(), any())).thenReturn(Optional.of(account(1L, TreasuryAccountKind.GUICHET)));
        when(accounts.findById(1L)).thenReturn(Optional.of(account(1L, TreasuryAccountKind.GUICHET)));
        when(movements.sumIncoming(1L)).thenReturn(BigDecimal.ZERO);
        when(movements.sumOutgoing(1L)).thenReturn(BigDecimal.ZERO);
        CashCountRequest request = new CashCountRequest(
                1L, LocalDate.of(2026, 12, 1), List.of(new BillLineRequest(1000, "BILL", 1)), null, " ");
        CustomValidationException error = assertThrows(CustomValidationException.class, () -> service().count(request));
        assertTrue(error.getMessage().contains("écart"));
    }

    @Test
    void counterOverTheLimitRaisesAttention() {
        AgencyContext.setCurrentAgencyId(4L);
        when(accounts.findByAgencyIdAndKind(any(), any())).thenReturn(Optional.of(account(1L, TreasuryAccountKind.GUICHET)));
        when(accounts.findByAgencyIdAndActiveTrueOrderByIdAsc(4L)).thenReturn(List.of(account(1L, TreasuryAccountKind.GUICHET)));
        when(movements.sumIncoming(1L)).thenReturn(new BigDecimal("5000.00"));
        when(movements.sumOutgoing(1L)).thenReturn(BigDecimal.ZERO);
        when(parameters.getValue(TreasuryLedgerService.GUICHET_LIMIT)).thenReturn("1000");

        TreasuryAccountView view = service().listAccounts().get(0);

        assertTrue(view.attention());
        assertTrue(view.attentionMessage().contains("remise"));
    }

    @Test
    void aTransferOfZeroOrLessIsRejected() {
        for (String amount : new String[] {"0", "-500"}) {
            TreasuryTransferRequest request = new TreasuryTransferRequest(
                    1L, 2L, new BigDecimal(amount), "TRANSFER", "DOC-1", null);
            CustomValidationException error = assertThrows(CustomValidationException.class, () -> service().transfer(request));
            assertTrue(error.getMessage().contains("supérieur à zéro"));
        }
    }

    @Test
    void aTransferBeyondTheBalanceIsRejected() {
        AgencyContext.setCurrentAgencyId(4L);
        TreasuryAccount safe = account(1L, TreasuryAccountKind.COFFRE);
        TreasuryAccount bank = account(2L, TreasuryAccountKind.BANQUE);
        when(accounts.findByAgencyIdAndKind(any(), any())).thenReturn(Optional.of(safe));
        when(accounts.findById(1L)).thenReturn(Optional.of(safe));
        when(accounts.findById(2L)).thenReturn(Optional.of(bank));
        when(accounts.lockById(1L)).thenReturn(Optional.of(safe));
        when(movements.sumIncoming(1L)).thenReturn(new BigDecimal("1000.00"));
        when(movements.sumOutgoing(1L)).thenReturn(BigDecimal.ZERO);
        TreasuryTransferRequest request = new TreasuryTransferRequest(
                1L, 2L, new BigDecimal("5000"), "TRANSFER", "DOC-1", null);

        CustomValidationException error = assertThrows(CustomValidationException.class, () -> service().transfer(request));

        assertTrue(error.getMessage().contains("ne couvre pas"));
        org.mockito.Mockito.verify(movements, org.mockito.Mockito.never()).saveAndFlush(any());
    }

    private TreasuryLedgerService service() {
        return new TreasuryLedgerService(accounts, movements, counts, financeDays, parameters, users,
                org.mockito.Mockito.mock(FinanceDocumentStorage.class));
    }

    private static TreasuryAccount account(Long id, TreasuryAccountKind kind) {
        TreasuryAccount account = new TreasuryAccount();
        account.setId(id);
        account.setAgencyId(4L);
        account.setKind(kind);
        account.setLabel(kind.name());
        account.setActive(true);
        return account;
    }
}
