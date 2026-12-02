package com.optimize.elykia.finance.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserPermission;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.common.securities.service.ParameterService;
import com.optimize.elykia.finance.api.CashDebtPort;
import com.optimize.elykia.finance.domain.CashGap;
import com.optimize.elykia.finance.domain.CashGapStatus;
import com.optimize.elykia.finance.domain.CommercialCashDay;
import com.optimize.elykia.finance.domain.CommercialCashDayState;
import com.optimize.elykia.finance.infrastructure.persistence.CashGapRepository;
import com.optimize.elykia.finance.infrastructure.persistence.CommercialCashDayRepository;
import com.optimize.elykia.finance.web.dto.GapDecisionRequest;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FinanceGapServiceTest {

    @Mock private CashGapRepository gaps;
    @Mock private CommercialCashDayRepository days;
    @Mock private CreditBalanceService credits;
    @Mock private CashDebtPort debts;
    @Mock private ParameterService parameters;
    @Mock private UserService users;

    private final LocalDate day = LocalDate.of(2026, 12, 1);

    @AfterEach
    void clearAgency() {
        AgencyContext.clear();
    }

    @Test
    void anOpenShortageIsCoveredByTheCreditBalance() {
        AgencyContext.setCurrentAgencyId(4L);
        CommercialCashDay commercialDay = openDay(new BigDecimal("80.00"));
        when(gaps.findByAgencyIdAndStatusNot(eq(4L), any())).thenReturn(List.of());
        when(days.findByAgencyIdAndStateIn(eq(4L), any())).thenReturn(List.of(commercialDay));
        when(gaps.findByAgencyIdAndCommercialUsernameAndBusinessDate(4L, "COM005", day)).thenReturn(Optional.empty());
        when(gaps.saveAndFlush(any())).thenAnswer(invocation -> {
            CashGap gap = invocation.getArgument(0);
            gap.setId(9L);
            return gap;
        });
        when(credits.take(eq(4L), eq("COM005"), eq(day), any(), anyString(), anyString()))
                .thenReturn(new BigDecimal("80.00"));
        when(gaps.findByAgencyId(eq(4L), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));

        service().list(Pageable.ofSize(20));

        assertEquals(CommercialCashDayState.SETTLED, commercialDay.getState());
        verify(days).save(commercialDay);
    }

    @Test
    void deferralCannotExceedTheConfiguredLimit() {
        AgencyContext.setCurrentAgencyId(4L);
        CashGap gap = openGap();
        when(gaps.findById(9L)).thenReturn(Optional.of(gap));
        when(days.findByCommercialUsernameAndBusinessDate("COM005", day)).thenReturn(Optional.of(openDay(new BigDecimal("50.00"))));
        when(parameters.getValue("FINANCE_GAP_MAX_DEFER_DAYS")).thenReturn("30");
        User user = mock(User.class);
        when(user.getPermissions()).thenReturn(Set.of(new UserPermission(UserPermissionConstant.FINANCE_GAP_DECIDE, true)));
        when(users.getCurrentUser()).thenReturn(user);

        CustomValidationException error = assertThrows(CustomValidationException.class, () -> service().decide(
                9L, new GapDecisionRequest("DEFER", LocalDate.now().plusDays(40), "Promesse de versement")));
        assertTrue(error.getMessage().contains("30"));
    }

    @Test
    void debtDecisionOpensACashShortage() {
        AgencyContext.setCurrentAgencyId(4L);
        CashGap gap = openGap();
        CommercialCashDay commercialDay = openDay(new BigDecimal("50.00"));
        when(gaps.findById(9L)).thenReturn(Optional.of(gap));
        when(days.findByCommercialUsernameAndBusinessDate("COM005", day)).thenReturn(Optional.of(commercialDay));
        when(debts.openShortage("COM005", day, new BigDecimal("50.00"), "Manquant constaté")).thenReturn("DET-ABC");
        when(gaps.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        User user = mock(User.class);
        when(user.getUsername()).thenReturn("ges");
        when(user.getPermissions()).thenReturn(Set.of(new UserPermission(UserPermissionConstant.FINANCE_GAP_DECIDE, true)));
        when(users.getCurrentUser()).thenReturn(user);

        var view = service().decide(9L, new GapDecisionRequest("DEBT", null, "Manquant constaté"));

        assertEquals("DET-ABC", view.debtReference());
        assertEquals(CommercialCashDayState.SETTLED, commercialDay.getState());
    }

    @Test
    void writeOffRequiresTheDedicatedPermission() {
        AgencyContext.setCurrentAgencyId(4L);
        when(gaps.findById(9L)).thenReturn(Optional.of(openGap()));
        User user = mock(User.class);
        when(user.getPermissions()).thenReturn(Set.of(new UserPermission(UserPermissionConstant.FINANCE_GAP_DECIDE, true)));
        when(users.getCurrentUser()).thenReturn(user);

        CustomValidationException error = assertThrows(CustomValidationException.class,
                () -> service().decide(9L, new GapDecisionRequest("WRITE_OFF", null, "Perte acceptée")));
        assertTrue(error.getMessage().contains("autorisé"));
    }

    private FinanceGapService service() {
        return new FinanceGapService(gaps, days, credits, debts, parameters, users);
    }

    private CommercialCashDay openDay(BigDecimal gap) {
        CommercialCashDay commercialDay = new CommercialCashDay();
        commercialDay.setAgencyId(4L);
        commercialDay.setCommercialUsername("COM005");
        commercialDay.setBusinessDate(day);
        commercialDay.setState(CommercialCashDayState.OPEN);
        commercialDay.setAmountDue(gap);
        commercialDay.setAmountDeposited(BigDecimal.ZERO.setScale(2));
        commercialDay.setGapAmount(gap);
        return commercialDay;
    }

    private CashGap openGap() {
        CashGap gap = new CashGap();
        gap.setId(9L);
        gap.setAgencyId(4L);
        gap.setCommercialUsername("COM005");
        gap.setBusinessDate(day);
        gap.setAmount(new BigDecimal("50.00"));
        gap.setCoveredAmount(BigDecimal.ZERO.setScale(2));
        gap.setStatus(CashGapStatus.OPEN);
        return gap;
    }
}
