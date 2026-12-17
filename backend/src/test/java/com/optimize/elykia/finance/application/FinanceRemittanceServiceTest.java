package com.optimize.elykia.finance.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.finance.domain.CashSalesRegisterSession;
import com.optimize.elykia.finance.domain.FinanceManagerRemittance;
import com.optimize.elykia.finance.domain.FinanceSessionRemittance;
import com.optimize.elykia.finance.domain.RemittanceStatus;
import com.optimize.elykia.finance.infrastructure.persistence.CashRegisterPaymentRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDepositPaymentRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceManagerRemittanceRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceSessionRemittanceRepository;
import com.optimize.elykia.finance.web.dto.ReceiveRemittanceRequest;
import com.optimize.elykia.finance.web.dto.SubmitRemittanceRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FinanceRemittanceServiceTest {

    @Mock private FinanceSessionRemittanceRepository sessions;
    @Mock private FinanceManagerRemittanceRepository remittances;
    @Mock private FinanceDepositPaymentRepository depositPayments;
    @Mock private com.optimize.elykia.finance.infrastructure.persistence.ExpenseRepository expenses;
    @Mock private CashRegisterPaymentRepository registerPayments;
    @Mock private TreasuryLedgerService treasury;
    @Mock private FinanceDayService financeDays;
    @Mock private UserService users;

    private final LocalDate start = LocalDate.of(2026, 11, 30);
    private final LocalDate end = LocalDate.of(2026, 12, 6);

    @AfterEach
    void clearAgency() {
        AgencyContext.clear();
    }

    @Test
    void closedSessionOpensAPendingRemittanceForTheCountedDrawer() {
        CashSalesRegisterSession session = new CashSalesRegisterSession();
        session.setId(5L);
        session.setAgencyId(4L);
        session.setCashierUsername("caisse");
        session.setSessionDate(start);
        session.setCountedClosing(1_000.0);
        session.setExpectedClosing(1_000.0);
        when(sessions.findBySessionId(5L)).thenReturn(Optional.empty());
        when(registerPayments.findBySessionIdOrderByIdAsc(5L)).thenReturn(List.of());
        when(sessions.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        FinanceSessionRemittance created = service().openFromClosedSession(session);

        assertEquals(RemittanceStatus.PENDING, created.getStatus());
        assertEquals(new BigDecimal("1000.00"), created.getExpectedCash());
        assertEquals(new BigDecimal("0.00"), created.getExpectedFlooz());
    }

    @Test
    void overlappingPeriodIsRejected() {
        AgencyContext.setCurrentAgencyId(4L);
        when(remittances.existsByAgencyIdAndStatus(4L, RemittanceStatus.PENDING)).thenReturn(false);
        when(remittances.countOverlapping(4L, start, end)).thenReturn(1L);
        SubmitRemittanceRequest request = new SubmitRemittanceRequest(start, end, new BigDecimal("100"), null);
        CustomValidationException error = assertThrows(CustomValidationException.class, () -> service().submit(request));
        assertTrue(error.getMessage().contains("chevauche"));
    }

    @Test
    void submitterCannotReceive() {
        AgencyContext.setCurrentAgencyId(4L);
        FinanceManagerRemittance remittance = new FinanceManagerRemittance();
        remittance.setId(8L);
        remittance.setAgencyId(4L);
        remittance.setStatus(RemittanceStatus.PENDING);
        remittance.setSubmittedBy("sec");
        remittance.setCountedAmount(new BigDecimal("100.00"));
        remittance.setCalculatedAmount(new BigDecimal("100.00"));
        when(remittances.findById(8L)).thenReturn(Optional.of(remittance));
        User user = mock(User.class);
        when(user.getUsername()).thenReturn("sec");
        when(users.getCurrentUser()).thenReturn(user);
        CustomValidationException error = assertThrows(CustomValidationException.class,
                () -> service().receive(8L, new ReceiveRemittanceRequest(new BigDecimal("100"), null)));
        assertTrue(error.getMessage().contains("réceptionner"));
    }

    @Test
    void depositInsideAReceivedRemittanceCannotBeCancelled() {
        when(remittances.existsByAgencyIdAndStatusAndPeriodStartLessThanEqualAndPeriodEndGreaterThanEqual(
                4L, RemittanceStatus.RECEIVED, start, start)).thenReturn(true);
        CustomValidationException error = assertThrows(CustomValidationException.class,
                () -> service().assertDepositCancellable(4L, start));
        assertTrue(error.getMessage().contains("remise déjà reçue"));
    }

    @Test
    void amountDueAddsCashDepositsAndReceivedSessionCash() {
        when(depositPayments.sumByAgencyAndStatusAndModeBetween(any(), any(), any(), any(), any()))
                .thenReturn(new BigDecimal("80.00"));
        when(sessions.sumRecountedCashBetween(any(), any(), any(), any())).thenReturn(new BigDecimal("20.00"));
        when(expenses.sumGuichetCharges(4L, start, end)).thenReturn(new BigDecimal("15.00"));
        BigDecimal due = service().calculated(4L, new FinanceRemittanceService.Period(start, end));
        assertEquals(new BigDecimal("85.00"), due);
    }

    private FinanceRemittanceService service() {
        return new FinanceRemittanceService(
                sessions, remittances, depositPayments, expenses, registerPayments, treasury, financeDays, users,
                org.mockito.Mockito.mock(com.optimize.elykia.finance.infrastructure.persistence.FiscalDocumentNumbers.class));
    }
}
