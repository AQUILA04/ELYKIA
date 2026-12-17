package com.optimize.elykia.finance.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserPermission;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.common.securities.service.ParameterService;
import com.optimize.elykia.finance.domain.ExpenseType;
import com.optimize.elykia.finance.domain.TreasuryAccountKind;
import com.optimize.elykia.finance.infrastructure.persistence.ExpenseRepository;
import com.optimize.elykia.finance.infrastructure.persistence.ExpenseTypeRepository;
import com.optimize.elykia.finance.web.dto.PayExpenseRequest;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FinanceExpenseServiceTest {

    @Mock private ExpenseRepository expenses;
    @Mock private ExpenseTypeRepository types;
    @Mock private TreasuryLedgerService treasury;
    @Mock private FinanceDayService financeDays;
    @Mock private ParameterService parameters;
    @Mock private UserService users;

    @AfterEach
    void clearAgency() {
        AgencyContext.clear();
    }

    @Test
    void aLargeExpenseRequiresTheReceiptReference() {
        AgencyContext.setCurrentAgencyId(4L);
        ExpenseType type = new ExpenseType();
        type.setId(3L);
        type.setName("Transport");
        type.setAttachmentRequiredAbove(new BigDecimal("5000.00"));
        when(types.findById(3L)).thenReturn(Optional.of(type));
        User user = mock(User.class);
        when(user.getPermissions()).thenReturn(Set.of(new UserPermission(UserPermissionConstant.FINANCE_EXPENSE_PAY, true)));
        when(users.getCurrentUser()).thenReturn(user);

        CustomValidationException error = assertThrows(CustomValidationException.class, () -> service().pay(
                new PayExpenseRequest(3L, new BigDecimal("8000"), LocalDate.of(2026, 12, 2),
                        "Taxi", "Course marché", "GUICHET", null), null));
        assertTrue(error.getMessage().contains("reçu"));
    }

    @Test
    void aLargeExpenseRequiresTheReceiptPhoto() {
        AgencyContext.setCurrentAgencyId(4L);
        ExpenseType type = new ExpenseType();
        type.setId(3L);
        type.setName("Transport");
        type.setAttachmentRequiredAbove(new BigDecimal("5000.00"));
        when(types.findById(3L)).thenReturn(Optional.of(type));
        User user = mock(User.class);
        when(user.getPermissions()).thenReturn(Set.of(new UserPermission(UserPermissionConstant.FINANCE_EXPENSE_PAY, true)));
        when(users.getCurrentUser()).thenReturn(user);

        CustomValidationException error = assertThrows(CustomValidationException.class, () -> service().pay(
                new PayExpenseRequest(3L, new BigDecimal("8000"), LocalDate.of(2026, 12, 2),
                        "Taxi", "Course marché", "GUICHET", "RECU-1"), null));
        assertTrue(error.getMessage().contains("photo"));
    }

    @Test
    void theSafeIsReservedToTheTreasuryMove() {
        AgencyContext.setCurrentAgencyId(4L);
        ExpenseType type = new ExpenseType();
        type.setId(3L);
        type.setName("Loyer");
        when(types.findById(3L)).thenReturn(Optional.of(type));
        User user = mock(User.class);
        when(user.getPermissions()).thenReturn(Set.of(new UserPermission(UserPermissionConstant.FINANCE_EXPENSE_PAY, true)));
        when(users.getCurrentUser()).thenReturn(user);

        CustomValidationException error = assertThrows(CustomValidationException.class, () -> service().pay(
                new PayExpenseRequest(3L, new BigDecimal("1000"), LocalDate.of(2026, 12, 2),
                        "Bailleur", "Loyer", TreasuryAccountKind.COFFRE.name(), null), null));
        assertTrue(error.getMessage().contains("gestionnaire"));
    }

    private FinanceExpenseService service() {
        return new FinanceExpenseService(expenses, types, treasury, financeDays, parameters, users,
                org.mockito.Mockito.mock(FinanceDocumentStorage.class),
                org.mockito.Mockito.mock(com.optimize.elykia.finance.infrastructure.persistence.FiscalDocumentNumbers.class));
    }
}
