package com.optimize.elykia.finance.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserPermission;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.finance.infrastructure.persistence.CashGapRepository;
import com.optimize.elykia.finance.infrastructure.persistence.ExpenseRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDayRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceManagerRemittanceRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceMonthClosureRepository;
import com.optimize.elykia.finance.infrastructure.persistence.TreasuryAccountRepository;
import com.optimize.elykia.finance.infrastructure.persistence.TreasuryMovementRepository;
import com.optimize.elykia.finance.web.dto.CloseMonthRequest;
import com.optimize.elykia.finance.web.dto.MonthClosureView;
import com.optimize.elykia.shared.pdf.PdfHtmlRenderer;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FinanceMonthClosureServiceTest {

    /** Date du test : fixe, en décembre, de sorte que novembre est un mois terminé quelle que soit la date du système. */
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 2);

    @Mock private FinanceMonthClosureRepository months;
    @Mock private FinanceDayRepository days;
    @Mock private com.optimize.elykia.finance.infrastructure.persistence.CommercialCashDayRepository commercialDays;
    @Mock private CashGapRepository gaps;
    @Mock private FinanceManagerRemittanceRepository remittances;
    @Mock private ExpenseRepository expenses;
    @Mock private TreasuryAccountRepository accounts;
    @Mock private TreasuryMovementRepository movements;
    @Mock private PdfHtmlRenderer pdf;
    @Mock private UserService users;

    @AfterEach
    void clearAgency() {
        AgencyContext.clear();
    }

    @Test
    void anOpenGapBlocksTheMonth() {
        AgencyContext.setCurrentAgencyId(4L);
        allowClose();
        when(months.findByAgencyIdAndMonthStart(4L, LocalDate.of(2026, 11, 1))).thenReturn(Optional.empty());
        when(days.findByAgencyIdAndBusinessDateBetween(any(), any(), any())).thenReturn(List.of());
        when(gaps.countByAgencyIdAndStatusAndBusinessDateBetween(any(), any(), any(), any())).thenReturn(1L);

        CustomValidationException error = assertThrows(CustomValidationException.class,
                () -> service().close("2026-11", new CloseMonthRequest(BigDecimal.ZERO, null)));
        assertTrue(error.getMessage().contains("écart"));
    }

    @Test
    void aBankGapRequiresANote() {
        AgencyContext.setCurrentAgencyId(4L);
        allowClose();
        ready();

        CustomValidationException error = assertThrows(CustomValidationException.class,
                () -> service().close("2026-11", new CloseMonthRequest(new BigDecimal("10.00"), " ")));
        assertTrue(error.getMessage().contains("relevé bancaire"));
    }

    @Test
    void aClearMonthCloses() {
        AgencyContext.setCurrentAgencyId(4L);
        allowClose();
        ready();
        when(months.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        MonthClosureView view = service().close("2026-11", new CloseMonthRequest(BigDecimal.ZERO, null));
        assertEquals("CLOSED", view.status());
        assertEquals(0, view.gapAmount().signum());
    }

    @Test
    void aDayWithActivityButNoClosureBlocksTheMonth() {
        AgencyContext.setCurrentAgencyId(4L);
        allowClose();
        when(months.findByAgencyIdAndMonthStart(4L, LocalDate.of(2026, 11, 1))).thenReturn(Optional.empty());
        when(commercialDays.activeDates(any(), any(), any())).thenReturn(List.of(LocalDate.of(2026, 11, 3)));

        CustomValidationException error = assertThrows(CustomValidationException.class,
                () -> service().close("2026-11", new CloseMonthRequest(BigDecimal.ZERO, null)));
        assertTrue(error.getMessage().contains("journée"));
    }

    @Test
    void theCurrentMonthCannotBeClosed() {
        AgencyContext.setCurrentAgencyId(4L);
        allowClose();
        String thisMonth = java.time.YearMonth.from(TODAY).toString();
        when(months.findByAgencyIdAndMonthStart(4L, java.time.YearMonth.from(TODAY).atDay(1))).thenReturn(Optional.empty());

        CustomValidationException error = assertThrows(CustomValidationException.class,
                () -> service().close(thisMonth, new CloseMonthRequest(BigDecimal.ZERO, null)));
        assertTrue(error.getMessage().contains("pas terminé"));
    }

    @Test
    void theBankBalanceStopsAtTheEndOfTheMonth() {
        AgencyContext.setCurrentAgencyId(4L);
        allowClose();
        ready();
        com.optimize.elykia.finance.domain.TreasuryAccount bank = new com.optimize.elykia.finance.domain.TreasuryAccount();
        bank.setId(7L);
        bank.setAgencyId(4L);
        bank.setKind(com.optimize.elykia.finance.domain.TreasuryAccountKind.BANQUE);
        when(accounts.findByAgencyIdAndActiveTrueOrderByIdAsc(4L)).thenReturn(List.of(bank));
        when(movements.sumIncomingUntil(7L, LocalDate.of(2026, 11, 30))).thenReturn(new BigDecimal("1000.00"));
        when(movements.sumOutgoingUntil(7L, LocalDate.of(2026, 11, 30))).thenReturn(BigDecimal.ZERO);
        when(months.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        MonthClosureView view = service().close("2026-11", new CloseMonthRequest(new BigDecimal("1000.00"), null));

        assertEquals(0, view.gapAmount().signum());
    }

    private void ready() {
        when(months.findByAgencyIdAndMonthStart(4L, LocalDate.of(2026, 11, 1))).thenReturn(Optional.empty());
        when(days.findByAgencyIdAndBusinessDateBetween(any(), any(), any())).thenReturn(List.of());
        when(gaps.countByAgencyIdAndStatusAndBusinessDateBetween(any(), any(), any(), any())).thenReturn(0L);
        when(remittances.countOverlappingStatus(any(), any(), any(), any())).thenReturn(0L);
        when(expenses.findGuichetCharges(any(), any(), any())).thenReturn(List.of());
        when(accounts.findByAgencyIdAndActiveTrueOrderByIdAsc(4L)).thenReturn(List.of());
    }

    private void allowClose() {
        User user = mock(User.class);
        when(user.getPermissions()).thenReturn(Set.of(new UserPermission(UserPermissionConstant.FINANCE_MONTH_CLOSE, true)));
        lenient().when(user.getUsername()).thenReturn("ges");
        when(users.getCurrentUser()).thenReturn(user);
    }

    private FinanceMonthClosureService service() {
        return new FinanceMonthClosureService(
                months, days, commercialDays, gaps, remittances, expenses, accounts, movements, pdf, users,
                com.optimize.elykia.shared.time.FixedClocks.at(TODAY),
                org.mockito.Mockito.mock(FiscalYearGuard.class));
    }
}
