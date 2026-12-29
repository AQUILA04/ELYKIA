package com.optimize.elykia.finance.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.finance.infrastructure.persistence.CashGapRepository;
import com.optimize.elykia.finance.infrastructure.persistence.CommercialCreditBalanceRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDaySheetRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDepositRepository;
import com.optimize.elykia.finance.web.dto.DaySheetView;
import com.optimize.elykia.finance.web.dto.SignDaySheetRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FinanceOwnDeskServiceTest {

    @Mock private FinanceDepositRepository deposits;
    @Mock private CashGapRepository gaps;
    @Mock private CommercialCreditBalanceRepository credits;
    @Mock private FinanceDaySheetRepository sheets;
    @Mock private FinanceDayService financeDays;
    @Mock private UserService users;

    @AfterEach
    void clearAgency() {
        AgencyContext.clear();
    }

    @Test
    void aClosedMonthRefusesTheSignedSheet() {
        AgencyContext.setCurrentAgencyId(4L);
        User user = mock(User.class);
        when(user.getUsername()).thenReturn("kofi");
        when(users.getCurrentUser()).thenReturn(user);
        doThrow(new CustomValidationException("Ce mois de caisse est clos."))
                .when(financeDays).ensureWritable(4L, LocalDate.of(2026, 11, 18));

        CustomValidationException error = assertThrows(CustomValidationException.class, () -> service().sign(
                new SignDaySheetRequest(LocalDate.of(2026, 11, 18),
                        new BigDecimal("100"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, null)));
        assertTrue(error.getMessage().contains("mois de caisse est clos"));
    }

    @Test
    void theSignedSheetKeepsTheLocalAmounts() {
        AgencyContext.setCurrentAgencyId(4L);
        User user = mock(User.class);
        when(user.getUsername()).thenReturn("kofi");
        when(users.getCurrentUser()).thenReturn(user);
        when(sheets.findByAgencyIdAndCommercialUsernameAndBusinessDate(any(), any(), any())).thenReturn(Optional.empty());
        when(sheets.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        DaySheetView view = service().sign(new SignDaySheetRequest(
                LocalDate.of(2026, 12, 2),
                new BigDecimal("1500"),
                new BigDecimal("800"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                "Fin de marché"));
        assertTrue(view.signed());
        assertTrue(view.credit().compareTo(new BigDecimal("1500.00")) == 0);
    }

    private FinanceOwnDeskService service() {
        return new FinanceOwnDeskService(deposits, gaps, credits, sheets, financeDays, users, java.time.Clock.systemDefaultZone());
    }
}
