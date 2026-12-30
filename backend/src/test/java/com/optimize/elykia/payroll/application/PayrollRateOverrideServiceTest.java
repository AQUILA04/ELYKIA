package com.optimize.elykia.payroll.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.organization.application.StaffContractLifecycleService;
import com.optimize.elykia.payroll.domain.PayrollActivityType;
import com.optimize.elykia.payroll.domain.PayrollContractRateOverride;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollContractRateOverrideRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PayrollRateOverrideServiceTest {

    @Mock private PayrollContractRateOverrideRepository overrideRepository;
    @Mock private CommissionScaleService commissionScaleService;
    @Mock private StaffContractLifecycleService contractLifecycleService;

    private PayrollRateOverrideService service;

    @BeforeEach
    void setUp() {
        service = new PayrollRateOverrideService(overrideRepository, commissionScaleService,
                contractLifecycleService, Clock.fixed(Instant.parse("2026-06-15T08:00:00Z"), ZoneOffset.UTC));
    }

    private static CommissionScaleService.OverrideWriteCommand command(String rate, String flat) {
        return new CommissionScaleService.OverrideWriteCommand(9L, PayrollActivityType.CREDIT_RECOVERY,
                rate != null ? new BigDecimal(rate) : null, flat != null ? new BigDecimal(flat) : null,
                LocalDate.of(2026, 6, 1), null, "Accord individuel");
    }

    @Test
    void exactlyOneValueWithinBoundsIsRequired() {
        assertThrows(CustomValidationException.class, () -> service.create(command(null, null)));
        assertThrows(CustomValidationException.class, () -> service.create(command("3", "100")));
        assertThrows(CustomValidationException.class, () -> service.create(command("101", null)));
        assertThrows(CustomValidationException.class, () -> service.create(command(null, "-1")));
        verify(commissionScaleService, never()).saveOverride(any());
    }

    @Test
    void stoppingKeepsThePastDays() {
        PayrollContractRateOverride override = new PayrollContractRateOverride();
        override.setStaffContractId(9L);
        override.setState(State.ENABLED);
        override.setEffectiveFrom(LocalDate.of(2026, 6, 1));
        when(overrideRepository.findById(4L)).thenReturn(Optional.of(override));
        when(overrideRepository.save(override)).thenReturn(override);

        assertEquals(LocalDate.of(2026, 6, 14), service.stop(4L).getEffectiveTo());
        assertEquals(State.ENABLED, override.getState());
    }
}
