package com.optimize.elykia.finance.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.finance.domain.FinanceMonthStatus;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDayRegularizationRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDayRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceMonthClosureRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FinanceDayServiceTest {

    @Mock private FinanceDayRepository days;
    @Mock private FinanceDayRegularizationRepository regularizations;
    @Mock private FinanceMonthClosureRepository months;
    @Mock private UserService users;
    @Mock private FiscalYearGuard fiscalYears;

    @Test
    void aClosedMonthBlocksEvenARegularization() {
        when(months.existsByAgencyIdAndMonthStartAndStatus(4L, LocalDate.of(2026, 11, 1), FinanceMonthStatus.CLOSED))
                .thenReturn(true);

        CustomValidationException error = assertThrows(CustomValidationException.class,
                () -> service().ensureWritable(4L, LocalDate.of(2026, 11, 18)));
        assertTrue(error.getMessage().contains("mois de caisse est clos"));
    }

    private FinanceDayService service() {
        return new FinanceDayService(days, regularizations, months, users, fiscalYears);
    }
}
