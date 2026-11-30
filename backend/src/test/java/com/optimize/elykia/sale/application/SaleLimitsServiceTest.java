package com.optimize.elykia.sale.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.sale.domain.CommercialSaleLimit;
import com.optimize.elykia.sale.infrastructure.persistence.CommercialSaleLimitRepository;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SaleLimitsServiceTest {

    @Mock private CommercialSaleLimitRepository limits;
    @Mock private CreditRepository credits;
    @Mock private UserService users;

    @Test
    void noLimitMeansNoCheck() {
        when(limits.findByCommercialUsernameIgnoreCase("kofi")).thenReturn(Optional.empty());
        assertDoesNotThrow(() -> new SaleLimitsService(limits, credits, users).assertWithinCommercialLimit("kofi", 50_000));
    }

    @Test
    void rejectsASaleAboveTheCommercialLimit() {
        CommercialSaleLimit limit = new CommercialSaleLimit();
        limit.setCommercialUsername("kofi");
        limit.setMaxOutstanding(100_000.0);
        when(limits.findByCommercialUsernameIgnoreCase("kofi")).thenReturn(Optional.of(limit));
        when(credits.sumOutstandingByCollector("kofi")).thenReturn(80_000.0);
        SaleLimitsService service = new SaleLimitsService(limits, credits, users);
        assertThrows(CustomValidationException.class, () -> service.assertWithinCommercialLimit("kofi", 30_000));
        assertDoesNotThrow(() -> service.assertWithinCommercialLimit("kofi", 20_000));
    }
}
