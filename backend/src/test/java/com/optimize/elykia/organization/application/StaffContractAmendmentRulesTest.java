package com.optimize.elykia.organization.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.organization.domain.StaffAmendmentStatus;
import com.optimize.elykia.organization.domain.StaffContract;
import com.optimize.elykia.organization.domain.StaffContractAmendment;
import com.optimize.elykia.organization.domain.StaffContractStatus;
import com.optimize.elykia.organization.infrastructure.persistence.StaffContractAmendmentRepository;
import com.optimize.elykia.organization.infrastructure.persistence.StaffContractRepository;
import com.optimize.elykia.organization.infrastructure.persistence.StaffContractTypeRefRepository;
import com.optimize.elykia.organization.infrastructure.persistence.StaffJobRoleRefRepository;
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
class StaffContractAmendmentRulesTest {

    @Mock private StaffContractRepository contractRepository;
    @Mock private StaffContractAmendmentRepository amendmentRepository;
    @Mock private StaffContractTypeRefRepository contractTypeRefRepository;
    @Mock private StaffJobRoleRefRepository jobRoleRefRepository;
    @Mock private StaffDirectoryService staffDirectoryService;
    @Mock private UserService userService;
    @Mock private StaffContractAlertScheduler alertScheduler;

    private StaffContractLifecycleService service;
    private StaffContract contract;

    @BeforeEach
    void setUp() {
        service = new StaffContractLifecycleService(contractRepository, amendmentRepository,
                contractTypeRefRepository, jobRoleRefRepository, staffDirectoryService, userService,
                alertScheduler, Clock.fixed(Instant.parse("2026-06-15T08:00:00Z"), ZoneOffset.UTC));
        contract = new StaffContract();
        contract.setId(9L);
        contract.setStartDate(LocalDate.of(2026, 1, 1));
        contract.setStatus(StaffContractStatus.ACTIVE);
        contract.setBaseSalary(new BigDecimal("100000"));
        when(contractRepository.findById(9L)).thenReturn(Optional.of(contract));
    }

    private StaffContractAmendment pending(LocalDate effectiveDate) {
        StaffContractAmendment amendment = new StaffContractAmendment();
        amendment.setId(3L);
        amendment.setStaffContractId(9L);
        amendment.setAmendmentNumber(1);
        amendment.setEffectiveDate(effectiveDate);
        amendment.setReason("Augmentation");
        amendment.setNewBaseSalary(new BigDecimal("120000"));
        when(amendmentRepository.findById(3L)).thenReturn(Optional.of(amendment));
        return amendment;
    }

    @Test
    void anAmendmentMustChangeSomething() {
        assertThrows(CustomValidationException.class, () -> service.requestAmendment(9L,
                new StaffContractLifecycleService.AmendmentCommand(
                        LocalDate.of(2026, 7, 1), "Rien", null, null, null, null)));
        verify(amendmentRepository, never()).save(any());
    }

    @Test
    void theContractDoesNotChangeBeforeTheEffectiveDate() {
        pending(LocalDate.of(2026, 7, 1));

        assertThrows(CustomValidationException.class, () -> service.decideAmendment(3L, true, null));
        assertEquals(new BigDecimal("100000"), contract.getBaseSalary());
    }

    @Test
    void anAmendmentDueIsAppliedAndARejectionNeedsAReason() {
        StaffContractAmendment amendment = pending(LocalDate.of(2026, 6, 15));
        when(amendmentRepository.save(amendment)).thenReturn(amendment);
        assertThrows(CustomValidationException.class, () -> service.decideAmendment(3L, false, " "));

        assertEquals(StaffAmendmentStatus.APPROVED, service.decideAmendment(3L, true, null).getStatus());
        assertEquals(new BigDecimal("120000"), contract.getBaseSalary());
    }
}
