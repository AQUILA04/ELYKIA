package com.optimize.elykia.finance.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserPermission;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.finance.domain.CommercialCreditBalance;
import com.optimize.elykia.finance.domain.CreditBalanceMovement;
import com.optimize.elykia.finance.infrastructure.persistence.CommercialCreditBalanceRepository;
import com.optimize.elykia.finance.infrastructure.persistence.CreditBalanceMovementRepository;
import com.optimize.elykia.finance.web.dto.RefundCreditBalanceRequest;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CreditBalanceServiceTest {

    @Mock private CommercialCreditBalanceRepository balances;
    @Mock private CreditBalanceMovementRepository movements;
    @Mock private TreasuryLedgerService treasury;
    @Mock private FinanceDayService financeDays;
    @Mock private UserService users;

    @AfterEach
    void clearAgency() {
        AgencyContext.clear();
    }

    @Test
    void aDepositWhoseSurplusWasUsedCannotBeCancelled() {
        when(movements.existsBySourceTypeAndSourceId("DEPOSIT_REVERSAL", "deposit-9")).thenReturn(false);
        when(movements.findBySourceTypeAndSourceId("DEPOSIT", "deposit-9")).thenReturn(List.of(surplus("10000.00")));
        when(balances.lockByAgencyAndCommercial(4L, "COM005")).thenReturn(Optional.of(header("0.00")));

        CustomValidationException error = assertThrows(CustomValidationException.class,
                () -> service().assertDepositReversible(9L));

        assertTrue(error.getMessage().contains("annulation"));
    }

    @Test
    void aDepositWhoseSurplusIsStillThereCanBeCancelled() {
        when(movements.existsBySourceTypeAndSourceId("DEPOSIT_REVERSAL", "deposit-9")).thenReturn(false);
        when(movements.findBySourceTypeAndSourceId("DEPOSIT", "deposit-9")).thenReturn(List.of(surplus("10000.00")));
        when(balances.lockByAgencyAndCommercial(4L, "COM005")).thenReturn(Optional.of(header("12000.00")));

        assertDoesNotThrow(() -> service().assertDepositReversible(9L));
    }

    @Test
    void aCreditBalanceIsRefundedOnlyWhenTheContractEnds() {
        AgencyContext.setCurrentAgencyId(4L);
        User user = mock(User.class);
        when(user.getPermissions()).thenReturn(
                Set.of(new UserPermission(UserPermissionConstant.FINANCE_CREDIT_BALANCE_REFUND, true)));
        lenient().when(user.getUsername()).thenReturn("ges");
        when(users.getCurrentUser()).thenReturn(user);

        CustomValidationException error = assertThrows(CustomValidationException.class, () -> service().refund(
                new RefundCreditBalanceRequest("COM005", new BigDecimal("1000"), "YEAR_END", "fin d'exercice")));

        assertTrue(error.getMessage().contains("fin du contrat"));
    }

    private CreditBalanceMovement surplus(String amount) {
        CreditBalanceMovement movement = new CreditBalanceMovement();
        movement.setAgencyId(4L);
        movement.setCommercialUsername("COM005");
        movement.setAmount(new BigDecimal(amount));
        return movement;
    }

    private CommercialCreditBalance header(String balance) {
        CommercialCreditBalance header = new CommercialCreditBalance();
        header.setAgencyId(4L);
        header.setCommercialUsername("COM005");
        header.setBalance(new BigDecimal(balance));
        return header;
    }

    private CreditBalanceService service() {
        return new CreditBalanceService(balances, movements, treasury, financeDays, users);
    }
}
