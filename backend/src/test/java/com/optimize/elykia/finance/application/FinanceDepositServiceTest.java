package com.optimize.elykia.finance.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserPermission;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.common.securities.service.ParameterService;
import com.optimize.elykia.finance.domain.CommercialCashCategory;
import com.optimize.elykia.finance.domain.CommercialCashDay;
import com.optimize.elykia.finance.domain.CommercialCashDayState;
import com.optimize.elykia.finance.domain.FinanceDay;
import com.optimize.elykia.finance.domain.FinanceDayStatus;
import com.optimize.elykia.finance.domain.FinanceDeposit;
import com.optimize.elykia.finance.domain.FinanceDepositStatus;
import com.optimize.elykia.finance.infrastructure.persistence.CommercialCashDayRepository;
import com.optimize.elykia.finance.infrastructure.persistence.CommercialCashEntryRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDayRegularizationRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDayRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDepositAllocationRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDepositCancellationRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDepositRepository;
import com.optimize.elykia.finance.web.dto.BillLineRequest;
import com.optimize.elykia.finance.web.dto.MobilePaymentRequest;
import com.optimize.elykia.finance.web.dto.ReceiveDepositRequest;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FinanceDepositServiceTest {

    @Mock private FinanceDepositRepository deposits;
    @Mock private FinanceDepositAllocationRepository allocations;
    @Mock private FinanceDepositCancellationRepository cancellations;
    @Mock private CommercialCashDayRepository days;
    @Mock private CommercialCashEntryRepository entries;
    @Mock private FinanceDayRepository financeDays;
    @Mock private FinanceDayRegularizationRepository regularizations;
    @Mock private FinanceDayService financeDayService;
    @Mock private ParameterService parameters;
    @Mock private UserService users;
    @Mock private TreasuryPosting treasury;
    @Mock private DepositRemittanceGuard remittances;
    @Mock private CreditBalanceService credits;
    @Mock private User user;

    private final LocalDate dayDate = LocalDate.of(2026, 12, 1);

    @AfterEach
    void clearAgency() {
        AgencyContext.clear();
    }

    @Test
    void receiveSettlesTheOpenDayAtTheExactAmount() {
        AgencyContext.setCurrentAgencyId(1L);
        when(users.getCurrentUser()).thenReturn(user);
        when(user.getUsername()).thenReturn("sec");
        when(deposits.findByIdempotencyKey("dep-1")).thenReturn(Optional.empty());
        when(deposits.saveAndFlush(any())).thenAnswer(invocation -> {
            FinanceDeposit deposit = invocation.getArgument(0);
            deposit.setId(7L);
            return deposit;
        });
        when(deposits.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(cancellations.findByDepositId(7L)).thenReturn(Optional.empty());

        CommercialCashDay day = openDay();
        when(days.findByAgencyIdAndCommercialUsernameAndStateInOrderByBusinessDateAsc(eq(1L), eq("COM005"), any()))
                .thenReturn(List.of(day));
        when(entries.sumByCategory("COM005", dayDate))
                .thenReturn(List.<Object[]>of(new Object[] {CommercialCashCategory.CREDIT, new BigDecimal("100.00")}));
        when(allocations.sumByCategory("COM005", dayDate, FinanceDepositStatus.RECEIVED)).thenReturn(List.<Object[]>of());
        when(days.findByCommercialUsernameAndBusinessDate("COM005", dayDate)).thenReturn(Optional.of(day));
        when(entries.sumAmount("COM005", dayDate)).thenReturn(new BigDecimal("100.00"));
        when(allocations.sumAmount("COM005", dayDate, FinanceDepositStatus.RECEIVED)).thenReturn(new BigDecimal("100.00"));

        var detail = service().receive(new ReceiveDepositRequest(
                "COM005", "dep-1", List.of(new BillLineRequest(50, "COIN", 2)), List.of(), List.of()));

        assertEquals("VRS-00000007", detail.deposit().receiptNumber());
        assertTrue(detail.deposit().authenticityCode().startsWith("ELY-"));
        assertEquals(CommercialCashDayState.DEPOSITED, day.getState());
        assertEquals(0, day.getAmountDeposited().compareTo(new BigDecimal("100.00")));
        assertEquals(0, day.getGapAmount().compareTo(BigDecimal.ZERO));
    }

    @Test
    void floozWithoutAReferenceIsRejected() {
        AgencyContext.setCurrentAgencyId(1L);
        CustomValidationException error = assertThrows(CustomValidationException.class, () -> service().receive(
                new ReceiveDepositRequest(
                        "COM005",
                        "dep-2",
                        List.of(),
                        List.of(new MobilePaymentRequest("FLOOZ", new BigDecimal("1000"), " ")),
                        List.of())));
        assertEquals("La référence Flooz est obligatoire.", error.getMessage());
        verify(deposits, never()).saveAndFlush(any());
    }

    @Test
    void cancelAfterTheShortWindowIsRejected() {
        AgencyContext.setCurrentAgencyId(1L);
        when(users.getCurrentUser()).thenReturn(user);
        when(user.getPermissions()).thenReturn(Set.of(new UserPermission(UserPermissionConstant.FINANCE_DEPOSIT_CANCEL, true)));
        when(parameters.getValue("FINANCE_DEPOSIT_CANCEL_DAYS")).thenReturn("3");
        FinanceDeposit deposit = received(LocalDate.now().minusDays(10));
        when(deposits.findById(3L)).thenReturn(Optional.of(deposit));

        CustomValidationException error = assertThrows(CustomValidationException.class,
                () -> service().cancel(3L, new com.optimize.elykia.finance.web.dto.CancelDepositRequest("erreur de saisie")));

        assertTrue(error.getMessage().contains("3 jours"));
        verify(cancellations, never()).save(any());
    }

    @Test
    void aClosedFinanceDayRejectsCancellationWithoutTheUnlimitedPermission() {
        AgencyContext.setCurrentAgencyId(1L);
        when(users.getCurrentUser()).thenReturn(user);
        when(user.getPermissions()).thenReturn(Set.of(new UserPermission(UserPermissionConstant.FINANCE_DEPOSIT_CANCEL, true)));
        when(parameters.getValue("FINANCE_DEPOSIT_CANCEL_DAYS")).thenReturn("3");
        FinanceDeposit deposit = received(LocalDate.now());
        when(deposits.findById(3L)).thenReturn(Optional.of(deposit));
        FinanceDay closed = new FinanceDay();
        closed.setStatus(FinanceDayStatus.CLOSED);
        when(financeDays.findByAgencyIdAndBusinessDate(1L, deposit.getBusinessDate())).thenReturn(Optional.of(closed));

        CustomValidationException error = assertThrows(CustomValidationException.class,
                () -> service().cancel(3L, new com.optimize.elykia.finance.web.dto.CancelDepositRequest("erreur de saisie")));

        assertEquals("Cette journée de caisse est close.", error.getMessage());
        verify(cancellations, never()).save(any());
    }

    @Test
    void cancellingADepositBornFromAnRmRemittanceIsRejectedBeforeTreasuryMoves() {
        AgencyContext.setCurrentAgencyId(1L);
        when(users.getCurrentUser()).thenReturn(user);
        when(user.getPermissions()).thenReturn(Set.of(new UserPermission(UserPermissionConstant.FINANCE_DEPOSIT_CANCEL, true)));
        FinanceDeposit deposit = received(LocalDate.now());
        deposit.setIdempotencyKey("rm-remittance:55:COM005");
        when(deposits.findById(3L)).thenReturn(Optional.of(deposit));

        CustomValidationException error = assertThrows(CustomValidationException.class,
                () -> service().cancel(3L, new com.optimize.elykia.finance.web.dto.CancelDepositRequest("erreur de saisie")));

        assertTrue(error.getMessage().contains("chef de recouvrement"));
        verify(treasury, never()).reverseDeposit(any());
        verify(cancellations, never()).save(any());
    }

    private FinanceDeposit received(LocalDate date) {
        FinanceDeposit deposit = new FinanceDeposit();
        deposit.setId(3L);
        deposit.setAgencyId(1L);
        deposit.setCommercialUsername("COM005");
        deposit.setStatus(FinanceDepositStatus.RECEIVED);
        deposit.setBusinessDate(date);
        deposit.setAllocations(new ArrayList<>());
        return deposit;
    }

    private CommercialCashDay openDay() {
        CommercialCashDay day = new CommercialCashDay();
        day.setAgencyId(1L);
        day.setCommercialUsername("COM005");
        day.setBusinessDate(dayDate);
        day.setState(CommercialCashDayState.OPEN);
        day.setAmountDue(new BigDecimal("100.00"));
        day.setAmountDeposited(BigDecimal.ZERO.setScale(2));
        day.setGapAmount(new BigDecimal("100.00"));
        return day;
    }

    private FinanceDepositService service() {
        return new FinanceDepositService(
                deposits, allocations, cancellations, days, entries, financeDays, regularizations,
                financeDayService, parameters, users, treasury, remittances, credits,
                org.mockito.Mockito.mock(com.optimize.elykia.finance.infrastructure.persistence.FiscalDocumentNumbers.class),
                org.mockito.Mockito.mock(org.springframework.context.ApplicationEventPublisher.class));
    }
}
