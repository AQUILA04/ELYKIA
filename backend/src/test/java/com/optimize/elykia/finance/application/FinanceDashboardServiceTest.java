package com.optimize.elykia.finance.application;

import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.service.ParameterService;
import com.optimize.elykia.finance.domain.CashGapStatus;
import com.optimize.elykia.finance.infrastructure.persistence.CashGapRepository;
import com.optimize.elykia.finance.infrastructure.persistence.CommercialCashDayRepository;
import com.optimize.elykia.finance.infrastructure.persistence.ExpenseRepository;
import com.optimize.elykia.finance.infrastructure.persistence.ExpenseTypeRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDayRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceManagerRemittanceRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceMonthClosureRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceSessionRemittanceRepository;
import com.optimize.elykia.finance.infrastructure.persistence.TreasuryAccountClosureRepository;
import com.optimize.elykia.finance.infrastructure.persistence.TreasuryAccountRepository;
import com.optimize.elykia.finance.infrastructure.persistence.TreasuryMovementRepository;
import com.optimize.elykia.finance.web.dto.FinanceDashboardView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FinanceDashboardServiceTest {

    @Mock private CommercialCashDayRepository commercialDays;
    @Mock private CashGapRepository gaps;
    @Mock private FinanceSessionRemittanceRepository sessions;
    @Mock private FinanceManagerRemittanceRepository remittances;
    @Mock private FinanceDayRepository days;
    @Mock private FinanceMonthClosureRepository months;
    @Mock private TreasuryAccountRepository accounts;
    @Mock private TreasuryMovementRepository movements;
    @Mock private TreasuryAccountClosureRepository closures;
    @Mock private ExpenseRepository expenses;
    @Mock private ExpenseTypeRepository types;
    @Mock private ParameterService parameters;

    @AfterEach
    void clearAgency() {
        AgencyContext.clear();
    }

    @Test
    void anAgedGapIsListedFirst() {
        AgencyContext.setCurrentAgencyId(4L);
        when(commercialDays.findAllByAgencyIdAndBusinessDate(any(), any())).thenReturn(List.of());
        when(commercialDays.countByAgencyIdAndBusinessDateAndStateIn(any(), any(), any())).thenReturn(0L);
        when(gaps.countByAgencyIdAndStatus(any(), any())).thenReturn(1L);
        when(gaps.countByAgencyIdAndStatusAndBusinessDateBefore(any(), any(), any())).thenReturn(1L);
        when(gaps.sumRemaining(4L, CashGapStatus.OPEN)).thenReturn(new BigDecimal("500"));
        when(sessions.countByAgencyIdAndStatus(any(), any())).thenReturn(0L);
        when(remittances.countByAgencyIdAndStatus(any(), any())).thenReturn(0L);
        when(days.findByAgencyIdAndBusinessDate(any(), any())).thenReturn(Optional.empty());
        when(months.existsByAgencyIdAndMonthStartAndStatus(any(), any(), any())).thenReturn(true);
        when(accounts.findByAgencyIdAndActiveTrueOrderByIdAsc(4L)).thenReturn(List.of());
        when(expenses.countMissingReceipt(any(), any(), any())).thenReturn(0L);
        when(types.findAll()).thenReturn(List.of());
        when(parameters.getValue("FINANCE_MONTH_CLOSE_DAYS")).thenReturn("5");

        FinanceDashboardView view = service().dashboard();
        assertTrue(view.attentions().get(0).label().contains("plus de 2 jours"));
    }

    private FinanceDashboardService service() {
        return new FinanceDashboardService(
                commercialDays, gaps, sessions, remittances, days, months, accounts, movements,
                closures, expenses, types, parameters);
    }
}
