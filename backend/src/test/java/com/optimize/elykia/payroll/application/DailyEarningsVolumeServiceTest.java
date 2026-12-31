package com.optimize.elykia.payroll.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserAccount;
import com.optimize.common.securities.repository.UserRepository;
import com.optimize.elykia.organization.domain.StaffMember;
import com.optimize.elykia.organization.infrastructure.persistence.CommercialAccountAssignmentRepository;
import com.optimize.elykia.organization.infrastructure.persistence.StaffMemberRepository;
import com.optimize.elykia.payroll.domain.PayrollActivityType;
import com.optimize.elykia.payroll.domain.PayrollDailyEarning;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollDailyEarningRepository;
import com.optimize.elykia.sale.api.PayrollSaleVolumeApi;
import com.optimize.elykia.tontine.api.PayrollTontineVolumeApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DailyEarningsVolumeServiceTest {

    @Mock private StaffMemberRepository staffMemberRepository;
    @Mock private CommercialAccountAssignmentRepository assignmentRepository;
    @Mock private UserRepository userRepository;
    @Mock private PayrollSaleVolumeApi saleVolumes;
    @Mock private PayrollTontineVolumeApi tontineVolumes;
    @Mock private com.optimize.elykia.customer.api.PayrollBookletVolumeApi bookletVolumes;
    @Mock private DailyEarningsCalculator calculator;
    @Mock private PayrollDailyEarningRepository dailyEarningRepository;
    @Mock private com.optimize.elykia.finance.api.CashDepositCoveragePort depositCoverage;

    private DailyEarningsVolumeService service;

    @BeforeEach
    void setUp() {
        service = new DailyEarningsVolumeService(
                staffMemberRepository, assignmentRepository, userRepository,
                saleVolumes, tontineVolumes, bookletVolumes, calculator, dailyEarningRepository, depositCoverage);
    }

    @Test
    void validatedSaleVolumeIsPassedToTheCalculator() {
        LocalDate day = LocalDate.of(2026, 12, 29);
        User user = user("com01", 7L);
        StaffMember staff = staff(3L, 7L);
        when(userRepository.findByUserAccount_usernameIgnoreCase("com01")).thenReturn(Optional.of(user));
        when(assignmentRepository.findByUserIdAndState(7L, State.ENABLED)).thenReturn(List.of());
        when(staffMemberRepository.findByUserId(7L)).thenReturn(Optional.of(staff));
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));
        when(dailyEarningRepository.findByStaffMemberIdAndBusinessDate(3L, day)).thenReturn(Optional.empty());
        when(saleVolumes.creditSales(any(), eq(day)))
                .thenReturn(new PayrollSaleVolumeApi.Volume(new BigDecimal("100000"), 1));
        when(saleVolumes.cashSales(any(), eq(day))).thenReturn(PayrollSaleVolumeApi.Volume.zero());
        stubNoRecovery(day);
        stubNoOnlineNorFee(day);
        when(tontineVolumes.collections(any(), eq(day))).thenReturn(PayrollTontineVolumeApi.Volume.zero());
        PayrollDailyEarning saved = new PayrollDailyEarning();
        saved.setGrossVariable(new BigDecimal("2000.00"));
        when(calculator.computeForDay(any())).thenReturn(saved);

        Optional<PayrollDailyEarning> result = service.recomputeForCollector("com01", day);

        assertThat(result).contains(saved);
        ArgumentCaptor<DailyEarningsCalculator.ComputeDailyEarningCommand> command =
                ArgumentCaptor.forClass(DailyEarningsCalculator.ComputeDailyEarningCommand.class);
        verify(calculator).computeForDay(command.capture());
        assertThat(command.getValue().activityVolumes())
                .containsEntry(PayrollActivityType.CREDIT_SALE, new BigDecimal("100000"));
        assertThat(command.getValue().operationCounts()).containsEntry(PayrollActivityType.CREDIT_SALE, 1);
    }

    @Test
    void missingStaffDoesNotInventAnEarning() {
        LocalDate day = LocalDate.of(2026, 12, 29);
        when(userRepository.findByUserAccount_usernameIgnoreCase("inconnu")).thenReturn(Optional.empty());

        assertThat(service.recomputeForCollector("inconnu", day)).isEmpty();
        verify(calculator, never()).computeForDay(any());
    }

    @Test
    void stakeCommissionWaitsForTheDepositThenIsAcquired() {
        LocalDate day = LocalDate.of(2026, 12, 29);
        User user = user("com01", 7L);
        StaffMember staff = staff(3L, 7L);
        PayrollDailyEarning earning = new PayrollDailyEarning();
        earning.setStaffMemberId(3L);
        earning.setBusinessDate(day);
        var line = new com.optimize.elykia.payroll.domain.PayrollDailyEarningLine();
        line.setActivityType(PayrollActivityType.TONTINE_COLLECTION);
        line.setEarnedAmount(new BigDecimal("100"));
        earning.addLine(line);
        var piece = new PayrollTontineVolumeApi.Piece("tontine-collection:5", new BigDecimal("10000"));
        when(userRepository.findByUserAccount_usernameIgnoreCase("com01")).thenReturn(Optional.of(user));
        when(assignmentRepository.findByUserIdAndState(7L, State.ENABLED)).thenReturn(List.of());
        when(staffMemberRepository.findByUserId(7L)).thenReturn(Optional.of(staff));
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));
        when(dailyEarningRepository.findForPendingRefresh(eq(3L), any())).thenReturn(List.of(earning));
        stubNoRecovery(day);
        stubNoOnlineNorFee(day);
        when(saleVolumes.creditSales(any(), eq(day))).thenReturn(PayrollSaleVolumeApi.Volume.zero());
        when(saleVolumes.cashSales(any(), eq(day))).thenReturn(PayrollSaleVolumeApi.Volume.zero());
        when(tontineVolumes.collections(any(), eq(day))).thenReturn(
                new PayrollTontineVolumeApi.Volume(new BigDecimal("10000"), 1, List.of(piece)));
        when(depositCoverage.undepositedShares(any()))
                .thenReturn(java.util.Map.of("tontine-collection:5", BigDecimal.ONE))
                .thenReturn(java.util.Map.of("tontine-collection:5", BigDecimal.ZERO));

        service.refreshPending("com01", day);
        assertThat(earning.getPendingAmount()).isEqualByComparingTo("100");
        assertThat(line.getPayableAmount()).isEqualByComparingTo("0");

        service.refreshPending("com01", day);
        assertThat(earning.getPendingAmount()).isEqualByComparingTo("0");
        assertThat(line.getPayableAmount()).isEqualByComparingTo("100");
    }

    private void stubNoRecovery(LocalDate day) {
        when(saleVolumes.creditRecoveries(any(), eq(day), any())).thenReturn(PayrollSaleVolumeApi.Volume.zero());
        when(saleVolumes.recoveryManagerCollections(any(), eq(day), anyBoolean(), anyInt()))
                .thenReturn(PayrollSaleVolumeApi.Volume.zero());
        when(saleVolumes.sharedRecoveries(any(), eq(day), anyInt())).thenReturn(PayrollSaleVolumeApi.Volume.zero());
    }

    private void stubNoOnlineNorFee(LocalDate day) {
        when(tontineVolumes.onlineCollections(any(), eq(day))).thenReturn(PayrollTontineVolumeApi.Volume.zero());
        when(tontineVolumes.membershipFees(any(), eq(day))).thenReturn(PayrollTontineVolumeApi.Volume.zero());
    }

    private static User user(String username, Long id) {
        UserAccount account = new UserAccount();
        account.setUsername(username);
        User user = new User();
        user.setId(id);
        user.setUserAccount(account);
        return user;
    }

    private static StaffMember staff(Long id, Long userId) {
        StaffMember member = new StaffMember();
        member.setId(id);
        member.setUserId(userId);
        member.setState(State.ENABLED);
        return member;
    }
}
