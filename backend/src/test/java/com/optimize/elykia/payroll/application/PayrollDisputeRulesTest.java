package com.optimize.elykia.payroll.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.organization.application.StaffDirectoryService;
import com.optimize.elykia.organization.domain.StaffMember;
import com.optimize.elykia.organization.infrastructure.persistence.StaffMemberRepository;
import com.optimize.elykia.payroll.domain.PayrollDailyEarning;
import com.optimize.elykia.payroll.domain.PayrollDisputeStatus;
import com.optimize.elykia.payroll.domain.PayrollEarningDispute;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollDailyEarningRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollEarningAdjustmentRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollEarningDisputeRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PayrollDisputeRulesTest {

    @Mock private PayrollDailyEarningRepository dailyEarningRepository;
    @Mock private PayrollEarningAdjustmentRepository adjustmentRepository;
    @Mock private PayrollEarningDisputeRepository disputeRepository;
    @Mock private CommissionScaleService commissionScaleService;
    @Mock private StaffDirectoryService staffDirectoryService;
    @Mock private StaffMemberRepository staffMemberRepository;
    @Mock private UserService userService;
    @Mock private Clock clock;

    @InjectMocks private DailyEarningsCalculator calculator;
    @InjectMocks private PayrollDisputeQueryService queryService;

    private static StaffMember member(Long id, Long userId, Long agencyId) {
        StaffMember member = new StaffMember();
        member.setId(id);
        member.setUserId(userId);
        member.setAgencyId(agencyId);
        member.setFirstName("Ama");
        member.setFullName("Ama Koffi");
        member.setLastName("Koffi");
        return member;
    }

    private static PayrollEarningDispute dispute(Long id, Long staffId) {
        PayrollEarningDispute d = new PayrollEarningDispute();
        d.setId(id);
        d.setStaffMemberId(staffId);
        d.setDailyEarningId(30L);
        d.setReason("Collecte oubliée");
        d.setCreatedAt(LocalDateTime.of(2026, 12, 1, 8, 0));
        return d;
    }

    @Test
    void resendingTheSameDisputeReturnsTheOpenOne() {
        when(staffDirectoryService.getMyProfile()).thenReturn(member(1L, 7L, 1L));
        PayrollDailyEarning earning = new PayrollDailyEarning();
        earning.setId(30L);
        earning.setStaffMemberId(1L);
        when(dailyEarningRepository.findById(30L)).thenReturn(Optional.of(earning));
        when(disputeRepository.existsByDailyEarningIdAndStatus(30L, PayrollDisputeStatus.OPEN)).thenReturn(true);
        PayrollEarningDispute open = dispute(5L, 1L);
        when(disputeRepository.findByStaffMemberIdOrderByCreatedAtDesc(1L)).thenReturn(List.of(open));

        assertSame(open, calculator.openMyDispute(30L, " Collecte oubliée ", null));
        assertThrows(CustomValidationException.class, () -> calculator.openMyDispute(30L, "Autre motif", null));
        assertThrows(CustomValidationException.class,
                () -> calculator.openMyDispute(30L, "Motif", new BigDecimal("-1")));
        verify(disputeRepository, never()).save(any());
    }

    @Test
    void nobodyDecidesTheirOwnDispute() {
        when(disputeRepository.findById(5L)).thenReturn(Optional.of(dispute(5L, 1L)));
        when(staffDirectoryService.getById(1L)).thenReturn(member(1L, 7L, 1L));
        User user = new User();
        user.setId(7L);
        when(userService.getCurrentUser()).thenReturn(user);

        assertThrows(CustomValidationException.class,
                () -> calculator.resolveDispute(5L, true, "ok", BigDecimal.TEN));
        verify(adjustmentRepository, never()).save(any());
    }

    @Test
    void theDecisionQueueShowsOnlyTheWorkingAgency() {
        when(disputeRepository.findAll()).thenReturn(List.of(dispute(5L, 1L), dispute(6L, 2L)));
        when(staffDirectoryService.resolveAgencyScope(null)).thenReturn(1L);
        when(staffMemberRepository.findAllById(any())).thenReturn(List.of(member(1L, 7L, 1L), member(2L, 8L, 2L)));

        List<PayrollDisputeQueryService.DisputeView> views = queryService.list(null);

        assertEquals(1, views.size());
        assertEquals(5L, views.get(0).id());
        assertEquals("Ama Koffi", views.get(0).staffFullName());
    }
}
