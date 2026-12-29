package com.optimize.elykia.finance.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserPermission;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.finance.api.AgencyDayCheck;
import com.optimize.elykia.finance.domain.FinanceDay;
import com.optimize.elykia.finance.domain.FinanceDayStatus;
import com.optimize.elykia.finance.domain.RemittanceStatus;
import com.optimize.elykia.finance.domain.TreasuryAccount;
import com.optimize.elykia.finance.domain.TreasuryAccountClosure;
import com.optimize.elykia.finance.domain.TreasuryAccountKind;
import com.optimize.elykia.finance.infrastructure.persistence.CommercialCashDayRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDayRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceSessionRemittanceRepository;
import com.optimize.elykia.finance.infrastructure.persistence.TreasuryAccountClosureRepository;
import com.optimize.elykia.finance.web.dto.CloseCashAccountRequest;
import com.optimize.elykia.shared.pdf.PdfHtmlRenderer;
import com.optimize.elykia.shared.security.UserPermissionConstant;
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
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FinanceAgencyCloseServiceTest {

    @Mock private TreasuryLedgerService treasury;
    @Mock private TreasuryAccountClosureRepository closures;
    @Mock private FinanceDayRepository financeDays;
    @Mock private FinanceSessionRemittanceRepository sessionRemittances;
    @Mock private CommercialCashDayRepository commercialDays;
    @Mock private PdfHtmlRenderer pdf;
    @Mock private UserService users;

    private final LocalDate day = LocalDate.of(2026, 12, 1);

    @AfterEach
    void clearAgency() {
        AgencyContext.clear();
    }

    @Test
    void secretaryCannotCloseTheSafe() {
        AgencyContext.setCurrentAgencyId(4L);
        TreasuryAccount safe = account(2L, TreasuryAccountKind.COFFRE);
        when(treasury.listAccountsRaw(4L)).thenReturn(List.of(safe));
        User user = mock(User.class);
        when(user.getPermissions()).thenReturn(Set.of(new UserPermission(UserPermissionConstant.FINANCE_CASH_COUNT, true)));
        when(users.getCurrentUser()).thenReturn(user);

        CustomValidationException error = assertThrows(CustomValidationException.class,
                () -> service().closeAccount(new CloseCashAccountRequest(2L, day, new BigDecimal("10"), null, null)));
        assertTrue(error.getMessage().contains("autorisé"));
    }

    @Test
    void saleCloseStopsTheRemainingAccountsAtBookBalance() {
        TreasuryAccount counter = account(1L, TreasuryAccountKind.GUICHET);
        when(treasury.listAccountsRaw(4L)).thenReturn(List.of(counter));
        when(closures.findByAccountIdAndBusinessDate(1L, day)).thenReturn(Optional.empty());
        when(treasury.balance(1L)).thenReturn(new BigDecimal("800.00"));
        when(financeDays.findByAgencyIdAndBusinessDate(4L, day)).thenReturn(Optional.empty());

        service().closeWithSale(4L, day, null, "ges");

        ArgumentCaptor<TreasuryAccountClosure> closure = ArgumentCaptor.forClass(TreasuryAccountClosure.class);
        verify(closures).save(closure.capture());
        assertTrue(closure.getValue().isClosedByAgencyClosure());
        assertEquals(FinanceAgencyCloseService.OFFICIAL_NOTE, closure.getValue().getNote());
        assertEquals(new BigDecimal("800.00"), closure.getValue().getCountedAmount());
        ArgumentCaptor<FinanceDay> saved = ArgumentCaptor.forClass(FinanceDay.class);
        verify(financeDays).save(saved.capture());
        assertEquals(FinanceDayStatus.CLOSED, saved.getValue().getStatus());
    }

    @Test
    void pendingSessionRemittanceBlocksTheChecklist() {
        when(sessionRemittances.countByAgencyIdAndStatusAndBusinessDate(4L, RemittanceStatus.PENDING, day)).thenReturn(1L);
        when(treasury.listAccountsRaw(4L)).thenReturn(List.of());

        AgencyDayCheck check = service().checks(4L, day).get(0);

        assertEquals("SESSION_REMITTANCES", check.code());
        assertTrue(check.blocking());
        assertTrue(!check.ok());
    }

    private FinanceAgencyCloseService service() {
        return new FinanceAgencyCloseService(
                treasury, closures, financeDays, sessionRemittances, commercialDays, pdf, users, event -> { });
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
