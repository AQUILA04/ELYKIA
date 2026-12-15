package com.optimize.elykia.payroll.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserAccount;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.organization.application.StaffDirectoryService;
import com.optimize.elykia.organization.domain.StaffContract;
import com.optimize.elykia.organization.domain.StaffMember;
import com.optimize.elykia.payroll.domain.PayrollActivityType;
import com.optimize.elykia.payroll.domain.PayrollCalcMode;
import com.optimize.elykia.payroll.domain.PayrollContractRateOverride;
import com.optimize.elykia.payroll.domain.PayrollDeductionItem;
import com.optimize.elykia.payroll.domain.PayrollDeductionStatus;
import com.optimize.elykia.payroll.domain.PayrollDeductionType;
import com.optimize.elykia.payroll.domain.PayrollPayslip;
import com.optimize.elykia.payroll.domain.PayrollRun;
import com.optimize.elykia.payroll.domain.PayrollRunStatus;
import com.optimize.elykia.payroll.domain.PayrollScaleRule;
import com.optimize.elykia.payroll.domain.StaffExitSettlement;
import com.optimize.elykia.payroll.domain.StaffExitSettlementStatus;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollContractRateOverrideRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollDailyEarningRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollDeductionItemRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollEarningAdjustmentRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollPaymentRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollPayslipRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollRoleScaleRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollRunRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollSalaryAdvanceRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollScaleHistoryRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollStaffLoanInstallmentRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollStaffLoanRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.StaffExitSettlementRepository;
import com.optimize.elykia.sale.application.DebtService;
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
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PayrollEngineTest {

    @Mock private PayrollRoleScaleRepository scaleRepository;
    @Mock private PayrollContractRateOverrideRepository overrideRepository;
    @Mock private PayrollScaleHistoryRepository scaleHistoryRepository;
    @Mock private PayrollRunRepository runRepository;
    @Mock private PayrollPayslipRepository payslipRepository;
    @Mock private PayrollPaymentRepository paymentRepository;
    @Mock private PayrollDailyEarningRepository dailyEarningRepository;
    @Mock private PayrollEarningAdjustmentRepository adjustmentRepository;
    @Mock private PayrollSalaryAdvanceRepository advanceRepository;
    @Mock private PayrollStaffLoanInstallmentRepository loanInstallmentRepository;
    @Mock private PayrollStaffLoanRepository loanRepository;
    @Mock private PayrollDeductionItemRepository deductionRepository;
    @Mock private StaffExitSettlementRepository exitSettlementRepository;
    @Mock private StaffDirectoryService staffDirectoryService;
    @Mock private DebtService debtService;
    @Mock private UserService userService;

    private final Clock fixedClock = Clock.fixed(Instant.parse("2026-06-28T10:00:00Z"), ZoneOffset.UTC);

    private CommissionScaleService scaleService;
    private PayrollDeductionService deductionService;
    private PayrollRunService runService;
    private StaffExitSettlementService exitService;

    @BeforeEach
    void setUp() {
        scaleService = new CommissionScaleService(
                scaleRepository, overrideRepository, scaleHistoryRepository, staffDirectoryService, userService, fixedClock);
        deductionService = new PayrollDeductionService(
                advanceRepository, loanRepository, deductionRepository, staffDirectoryService, userService, fixedClock);
        runService = new PayrollRunService(
                runRepository, payslipRepository, paymentRepository, dailyEarningRepository,
                adjustmentRepository, advanceRepository, loanInstallmentRepository, loanRepository,
                deductionRepository, staffDirectoryService, debtService, userService, fixedClock);
        exitService = new StaffExitSettlementService(
                exitSettlementRepository, staffDirectoryService, userService, fixedClock);
    }

    @Test
    void commissionScaleAppliesRateThresholdCapAndOverride() {
        PayrollScaleRule rule = new PayrollScaleRule();
        rule.setActivityType(PayrollActivityType.CREDIT_RECOVERY);
        rule.setCalcMode(PayrollCalcMode.PERCENTAGE);
        rule.setRatePercent(new BigDecimal("2.5000"));
        rule.setMinThreshold(new BigDecimal("50000"));
        rule.setMaxCap(new BigDecimal("25000"));

        // Below threshold -> 0
        assertEquals(new BigDecimal("0.00"),
                scaleService.calculateAmount(rule, null, new BigDecimal("40000"), 1));
        // Normal percentage: 200,000 * 2.5% = 5,000
        assertEquals(new BigDecimal("5000.00"),
                scaleService.calculateAmount(rule, null, new BigDecimal("200000"), 1));
        // Capped at 25,000
        assertEquals(new BigDecimal("25000.00"),
                scaleService.calculateAmount(rule, null, new BigDecimal("2000000"), 1));

        // Individual contract override 4%
        PayrollContractRateOverride ov = new PayrollContractRateOverride();
        ov.setOverrideRate(new BigDecimal("4.0000"));
        assertEquals(new BigDecimal("8000.00"),
                scaleService.calculateAmount(rule, ov, new BigDecimal("200000"), 1));
    }

    @Test
    void proratedBaseSalaryComputesMidMonthStart() {
        StaffContract c = new StaffContract();
        c.setBaseSalary(new BigDecimal("150000"));
        c.setStartDate(LocalDate.of(2026, 6, 16)); // 15 days out of 30 in June

        BigDecimal prorated = runService.computeProratedBaseSalary(
                c, LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 30));
        assertEquals(new BigDecimal("75000.00"), prorated);
    }

    @Test
    void advanceRequestEnforcesFiftyPercentBaseSalaryCap() {
        StaffMember m = new StaffMember();
        m.setId(1L);
        m.setAgencyId(1L);
        StaffContract c = new StaffContract();
        c.setBaseSalary(new BigDecimal("100000"));

        when(staffDirectoryService.getById(1L)).thenReturn(m);
        when(staffDirectoryService.getActiveContract(1L)).thenReturn(c);
        when(advanceRepository.findByStaffMemberIdAndPayrollMonthAndStatusIn(eq(1L), eq("2026-06"), any()))
                .thenReturn(List.of());

        assertThrows(CustomValidationException.class,
                () -> deductionService.requestAdvance(1L, "2026-06", new BigDecimal("60000"), "Urgence"));
    }

    @Test
    void payrollRunValidateEnforcesDualControlAndSettlesLinkedDebt() {
        PayrollRun run = new PayrollRun();
        run.setId(50L);
        run.setReference("PAY-202606-AG1");
        run.setPayrollMonth("2026-06");
        run.setPeriodStart(LocalDate.of(2026, 6, 1));
        run.setPeriodEnd(LocalDate.of(2026, 6, 30));
        run.setStatus(PayrollRunStatus.PREPARED);
        run.setPreparedBy("manager1");

        User sameUser = userWithUsername("manager1");
        when(runRepository.findById(50L)).thenReturn(Optional.of(run));
        when(userService.getCurrentUser()).thenReturn(sameUser);

        // Dual control blocks self-validation
        assertThrows(CustomValidationException.class, () -> runService.validate(50L));

        // Different validator succeeds and settles commercial debt
        User adminUser = userWithUsername("admin1");
        when(userService.getCurrentUser()).thenReturn(adminUser);

        PayrollPayslip slip = new PayrollPayslip();
        slip.setStaffMemberId(1L);
        slip.setGrossTotal(new BigDecimal("120000"));
        PayrollDeductionItem debtItem = new PayrollDeductionItem();
        debtItem.setDeductionType(PayrollDeductionType.COMMERCIAL_DEBT);
        debtItem.setAmount(new BigDecimal("15000"));
        debtItem.setDebtDocumentId(77L);
        debtItem.setStatus(PayrollDeductionStatus.PENDING);

        when(payslipRepository.findByPayrollRunIdOrderByStaffFullNameAsc(50L)).thenReturn(List.of(slip));
        when(dailyEarningRepository.findByStaffMemberIdAndBusinessDateBetweenOrderByBusinessDateAsc(any(), any(), any()))
                .thenReturn(List.of());
        when(adjustmentRepository.findByStaffMemberIdAndAppliedInRunIdIsNullAndTargetDateBetween(any(), any(), any()))
                .thenReturn(List.of());
        when(advanceRepository.findByStaffMemberIdAndPayrollMonthAndStatusIn(any(), any(), any())).thenReturn(List.of());
        when(loanInstallmentRepository.findDueForMemberAndMonth(any(), any(), any())).thenReturn(List.of());
        when(deductionRepository.findByStaffMemberIdAndPayrollMonthAndStatusOrderByPriorityOrderAscIdAsc(any(), any(), any()))
                .thenReturn(List.of(debtItem));
        when(runRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        PayrollRun validated = runService.validate(50L);
        assertEquals(PayrollRunStatus.VALIDATED, validated.getStatus());
        assertEquals("admin1", validated.getValidatedBy());
        verify(debtService).settleFromPayroll(eq(77L), eq(15000.0), any(), any());
    }

    @Test
    void exitSettlementRequiresCompleteSixPointChecklist() {
        StaffExitSettlement s = new StaffExitSettlement();
        s.setId(3L);
        s.setStaffMemberId(1L);
        s.setExitDate(LocalDate.of(2026, 6, 30));
        s.setExitReason("Démission");
        s.setStatus(StaffExitSettlementStatus.DRAFT);
        s.setChkContractTerminated(true);
        s.setChkAccountRevoked(true);
        // 4 points still false

        when(exitSettlementRepository.findById(3L)).thenReturn(Optional.of(s));
        assertThrows(CustomValidationException.class, () -> exitService.validate(3L));

        s.setChkStockReturned(true);
        s.setChkCashGapsCleared(true);
        s.setChkCreditBalanceRefunded(true);
        s.setChkLoansAndDebtsSettled(true);
        when(exitSettlementRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(userService.getCurrentUser()).thenReturn(userWithUsername("admin1"));

        StaffExitSettlement validated = exitService.validate(3L);
        assertEquals(StaffExitSettlementStatus.VALIDATED, validated.getStatus());
        verify(staffDirectoryService).markExited(1L, LocalDate.of(2026, 6, 30), "Démission");
    }

    private User userWithUsername(String username) {
        UserAccount acc = new UserAccount();
        acc.setUsername(username);
        User u = new User();
        u.setUserAccount(acc);
        return u;
    }
}
