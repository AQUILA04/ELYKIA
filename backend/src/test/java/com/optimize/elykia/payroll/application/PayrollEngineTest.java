package com.optimize.elykia.payroll.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserAccount;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.organization.application.StaffDirectoryService;
import com.optimize.elykia.organization.domain.StaffContract;
import com.optimize.elykia.organization.domain.StaffMember;
import com.optimize.elykia.organization.domain.StaffPaymentMode;
import com.optimize.elykia.organization.domain.StaffStatus;
import com.optimize.elykia.payroll.domain.PayrollActivityType;
import com.optimize.elykia.payroll.domain.PayrollAdvanceStatus;
import com.optimize.elykia.payroll.domain.PayrollCalcMode;
import com.optimize.elykia.payroll.domain.PayrollContractRateOverride;
import com.optimize.elykia.payroll.domain.PayrollDailyEarning;
import com.optimize.elykia.payroll.domain.PayrollDeductionItem;
import com.optimize.elykia.payroll.domain.PayrollDeductionStatus;
import com.optimize.elykia.payroll.domain.PayrollDeductionType;
import com.optimize.elykia.payroll.domain.PayrollDisputeStatus;
import com.optimize.elykia.payroll.domain.PayrollEarningAdjustment;
import com.optimize.elykia.payroll.domain.PayrollEarningDispute;
import com.optimize.elykia.payroll.domain.PayrollEarningStatus;
import com.optimize.elykia.payroll.domain.PayrollInstallmentStatus;
import com.optimize.elykia.payroll.domain.PayrollLoanStatus;
import com.optimize.elykia.payroll.domain.PayrollPayment;
import com.optimize.elykia.payroll.domain.PayrollPaymentStatus;
import com.optimize.elykia.payroll.domain.PayrollPayslip;
import com.optimize.elykia.payroll.domain.PayrollRoleScale;
import com.optimize.elykia.payroll.domain.PayrollRun;
import com.optimize.elykia.payroll.domain.PayrollRunStatus;
import com.optimize.elykia.payroll.domain.PayrollSalaryAdvance;
import com.optimize.elykia.payroll.domain.PayrollScaleRule;
import com.optimize.elykia.payroll.domain.PayrollScaleStatus;
import com.optimize.elykia.payroll.domain.PayrollStaffLoan;
import com.optimize.elykia.payroll.domain.PayrollStaffLoanInstallment;
import com.optimize.elykia.payroll.domain.StaffExitSettlement;
import com.optimize.elykia.payroll.domain.StaffExitSettlementStatus;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollContractRateOverrideRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollDailyEarningRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollDeductionItemRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollEarningAdjustmentRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollEarningDisputeRepository;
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
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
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
    @Mock private PayrollEarningDisputeRepository disputeRepository;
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
    private DailyEarningsCalculator dailyEarningsCalculator;
    private PayrollDeductionService deductionService;
    private PayrollRunService runService;
    private StaffExitSettlementService exitService;

    @BeforeEach
    void setUp() {
        scaleService = new CommissionScaleService(
                scaleRepository, overrideRepository, scaleHistoryRepository, staffDirectoryService, userService, fixedClock);
        dailyEarningsCalculator = new DailyEarningsCalculator(
                dailyEarningRepository, adjustmentRepository, disputeRepository,
                scaleService, staffDirectoryService, userService, fixedClock);
        deductionService = new PayrollDeductionService(
                advanceRepository, loanRepository, deductionRepository, staffDirectoryService, userService, fixedClock);
        runService = new PayrollRunService(
                runRepository, payslipRepository, paymentRepository, dailyEarningRepository,
                adjustmentRepository, advanceRepository, loanInstallmentRepository, loanRepository,
                deductionRepository, staffDirectoryService, debtService, userService, fixedClock);
        exitService = new StaffExitSettlementService(
                exitSettlementRepository, staffDirectoryService, userService, fixedClock);

        lenient().when(userService.getCurrentUser()).thenReturn(userWithUsername("manager1"));
    }

    // ─── CommissionScaleService ──────────────────────────────────────────────
    @Test
    void commissionScaleAppliesRateFlatThresholdCapAndOverride() {
        PayrollScaleRule rule = new PayrollScaleRule();
        rule.setActivityType(PayrollActivityType.CREDIT_RECOVERY);
        rule.setCalcMode(PayrollCalcMode.PERCENTAGE);
        rule.setRatePercent(new BigDecimal("2.5000"));
        rule.setMinThreshold(new BigDecimal("50000"));
        rule.setMaxCap(new BigDecimal("25000"));

        assertEquals(new BigDecimal("0.00"),
                scaleService.calculateAmount(rule, null, new BigDecimal("40000"), 1));
        assertEquals(new BigDecimal("5000.00"),
                scaleService.calculateAmount(rule, null, new BigDecimal("200000"), 1));
        assertEquals(new BigDecimal("25000.00"),
                scaleService.calculateAmount(rule, null, new BigDecimal("2000000"), 1));

        PayrollContractRateOverride ov = new PayrollContractRateOverride();
        ov.setOverrideRate(new BigDecimal("4.0000"));
        assertEquals(new BigDecimal("8000.00"),
                scaleService.calculateAmount(rule, ov, new BigDecimal("200000"), 1));

        PayrollScaleRule flatRule = new PayrollScaleRule();
        flatRule.setActivityType(PayrollActivityType.TONTINE_COLLECTION);
        flatRule.setCalcMode(PayrollCalcMode.FLAT_PER_OP);
        flatRule.setFlatAmount(new BigDecimal("150.00"));
        flatRule.setMinThreshold(BigDecimal.ZERO);
        assertEquals(new BigDecimal("750.00"),
                scaleService.calculateAmount(flatRule, null, new BigDecimal("10000"), 5));

        PayrollContractRateOverride flatOv = new PayrollContractRateOverride();
        flatOv.setOverrideFlat(new BigDecimal("200.00"));
        assertEquals(new BigDecimal("1000.00"),
                scaleService.calculateAmount(flatRule, flatOv, new BigDecimal("10000"), 5));
    }

    @Test
    void commissionScaleLifecycleAndSimulation() {
        when(scaleRepository.existsByCodeIgnoreCase("COM-2026")).thenReturn(false);
        when(scaleRepository.save(any())).thenAnswer(inv -> {
            PayrollRoleScale s = inv.getArgument(0);
            if (s.getId() == null) s.setId(11L);
            return s;
        });

        CommissionScaleService.ScaleWriteCommand cmd = new CommissionScaleService.ScaleWriteCommand(
                "com-2026", "Barème Commercial", "COMMERCIAL", 1L,
                LocalDate.of(2026, 1, 1), null, "Notes",
                List.of(new CommissionScaleService.RuleWriteCommand(
                        PayrollActivityType.CREDIT_RECOVERY, PayrollCalcMode.PERCENTAGE,
                        new BigDecimal("3.0"), BigDecimal.ZERO, BigDecimal.ZERO, null, null)));

        PayrollRoleScale created = scaleService.createDraft(cmd);
        assertEquals("COM-2026", created.getCode());
        assertEquals(PayrollScaleStatus.DRAFT, created.getStatus());

        when(scaleRepository.findById(11L)).thenReturn(Optional.of(created));
        PayrollRoleScale activated = scaleService.activate(11L);
        assertEquals(PayrollScaleStatus.ACTIVE, activated.getStatus());

        CommissionScaleService.SimulationResult sim = scaleService.simulate(
                new CommissionScaleService.SimulationRequest(
                        11L, "COMMERCIAL", 1L, LocalDate.of(2026, 6, 15),
                        Map.of(PayrollActivityType.CREDIT_RECOVERY, new BigDecimal("100000"))));
        assertEquals(new BigDecimal("3000.00"), sim.totalEarned());

        PayrollRoleScale archived = scaleService.archive(11L);
        assertEquals(PayrollScaleStatus.ARCHIVED, archived.getStatus());

        when(overrideRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        PayrollContractRateOverride savedOv = scaleService.saveOverride(
                new CommissionScaleService.OverrideWriteCommand(
                        5L, PayrollActivityType.CREDIT_RECOVERY, new BigDecimal("4.5"), null,
                        LocalDate.of(2026, 6, 1), null, "Senior"));
        assertEquals(new BigDecimal("4.5"), savedOv.getOverrideRate());
    }

    // ─── DailyEarningsCalculator ─────────────────────────────────────────────
    @Test
    void dailyEarningsComputeAdjustmentAndDisputeFlow() {
        StaffMember member = staffMember(1L, "EMP-001", "Jean Koffi");
        StaffContract contract = new StaffContract();
        contract.setId(9L);
        contract.setJobRoleCode("COMMERCIAL");
        contract.setBaseSalary(new BigDecimal("100000"));

        PayrollRoleScale scale = new PayrollRoleScale();
        scale.setId(11L);
        scale.setStatus(PayrollScaleStatus.ACTIVE);
        PayrollScaleRule rule = new PayrollScaleRule();
        rule.setId(21L);
        rule.setActivityType(PayrollActivityType.CREDIT_RECOVERY);
        rule.setCalcMode(PayrollCalcMode.PERCENTAGE);
        rule.setRatePercent(new BigDecimal("2.0"));
        rule.setMinThreshold(BigDecimal.ZERO);
        scale.addRule(rule);

        LocalDate day = LocalDate.of(2026, 6, 10);
        when(staffDirectoryService.getById(1L)).thenReturn(member);
        when(staffDirectoryService.getActiveContract(1L)).thenReturn(contract);
        when(dailyEarningRepository.findByStaffMemberIdAndBusinessDate(1L, day)).thenReturn(Optional.empty());
        when(scaleRepository.findApplicableScales("COMMERCIAL", 1L, day)).thenReturn(List.of(scale));
        when(overrideRepository.findActiveOverrides(9L, day)).thenReturn(List.of());
        when(adjustmentRepository.findByStaffMemberIdAndTargetDateBetweenOrderByCreatedAtDesc(1L, day, day))
                .thenReturn(List.of());
        when(dailyEarningRepository.save(any())).thenAnswer(inv -> {
            PayrollDailyEarning e = inv.getArgument(0);
            if (e.getId() == null) e.setId(300L);
            return e;
        });

        PayrollDailyEarning computed = dailyEarningsCalculator.computeForDay(
                new DailyEarningsCalculator.ComputeDailyEarningCommand(
                        1L, day, "com01", "REC-1",
                        Map.of(PayrollActivityType.CREDIT_RECOVERY, new BigDecimal("250000")),
                        Map.of(PayrollActivityType.CREDIT_RECOVERY, 3)));
        assertEquals(new BigDecimal("5000.00"), computed.getGrossVariable());
        assertEquals(new BigDecimal("5000.00"), computed.getNetVariable());

        // Frozen earning refuses recomputation
        computed.setStatus(PayrollEarningStatus.FROZEN);
        when(dailyEarningRepository.findByStaffMemberIdAndBusinessDate(1L, day)).thenReturn(Optional.of(computed));
        assertThrows(CustomValidationException.class, () -> dailyEarningsCalculator.computeForDay(
                new DailyEarningsCalculator.ComputeDailyEarningCommand(1L, day, "com01", "REC-1", Map.of(), Map.of())));

        // Negative adjustment (RG-22)
        when(adjustmentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        PayrollEarningAdjustment adj = dailyEarningsCalculator.recordAdjustment(
                new DailyEarningsCalculator.AdjustmentCommand(1L, day, new BigDecimal("-500"), "Annulation", "CANCEL-1"));
        assertEquals(new BigDecimal("-500.00"), adj.getAmount());

        // Dispute open & resolve (RG-31)
        when(staffDirectoryService.getMyProfile()).thenReturn(member);
        when(dailyEarningRepository.findById(300L)).thenReturn(Optional.of(computed));
        when(disputeRepository.existsByDailyEarningIdAndStatus(300L, PayrollDisputeStatus.OPEN)).thenReturn(false);
        when(disputeRepository.save(any())).thenAnswer(inv -> {
            PayrollEarningDispute d = inv.getArgument(0);
            if (d.getId() == null) d.setId(400L);
            return d;
        });

        PayrollEarningDispute opened = dailyEarningsCalculator.openMyDispute(300L, "Collecte oubliée", new BigDecimal("6000"));
        assertEquals(PayrollDisputeStatus.OPEN, opened.getStatus());

        when(disputeRepository.findById(400L)).thenReturn(Optional.of(opened));
        PayrollEarningDispute resolved = dailyEarningsCalculator.resolveDispute(400L, true, "Validé", new BigDecimal("1000"));
        assertEquals(PayrollDisputeStatus.APPROVED, resolved.getStatus());
    }

    // ─── PayrollDeductionService ─────────────────────────────────────────────
    @Test
    void advancesLoansAndDeductionsLifecycle() {
        StaffMember m = staffMember(1L, "EMP-001", "Jean Koffi");
        StaffContract c = new StaffContract();
        c.setBaseSalary(new BigDecimal("100000"));

        when(staffDirectoryService.getById(1L)).thenReturn(m);
        when(staffDirectoryService.getActiveContract(1L)).thenReturn(c);
        when(advanceRepository.findByStaffMemberIdAndPayrollMonthAndStatusIn(eq(1L), eq("2026-06"), any()))
                .thenReturn(List.of());

        // Over 50% cap rejected
        assertThrows(CustomValidationException.class,
                () -> deductionService.requestAdvance(1L, "2026-06", new BigDecimal("60000"), "Urgence"));

        // Valid advance -> approve -> disburse
        when(advanceRepository.save(any())).thenAnswer(inv -> {
            PayrollSalaryAdvance a = inv.getArgument(0);
            if (a.getId() == null) a.setId(10L);
            return a;
        });
        PayrollSalaryAdvance adv = deductionService.requestAdvance(1L, "2026-06", new BigDecimal("30000"), "Frais");
        assertEquals(PayrollAdvanceStatus.REQUESTED, adv.getStatus());

        when(advanceRepository.findById(10L)).thenReturn(Optional.of(adv));
        PayrollSalaryAdvance approved = deductionService.decideAdvance(10L, true);
        assertEquals(PayrollAdvanceStatus.APPROVED, approved.getStatus());

        PayrollSalaryAdvance disbursed = deductionService.disburseAdvance(10L);
        assertEquals(PayrollAdvanceStatus.DISBURSED, disbursed.getStatus());

        // Staff loan schedule with rounding carry on last installment
        when(loanRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        PayrollStaffLoan loan = deductionService.createLoan(
                new PayrollDeductionService.LoanCreateCommand(1L, new BigDecimal("100000"), 3, "2026-06", "Moto"));
        assertEquals(3, loan.getInstallments().size());
        assertEquals(new BigDecimal("33333.33"), loan.getInstallments().get(0).getAmount());
        assertEquals(new BigDecimal("33333.34"), loan.getInstallments().get(2).getAmount());

        // Ordered deduction item
        when(deductionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        PayrollDeductionItem item = deductionService.createDeduction(
                new PayrollDeductionService.DeductionCreateCommand(
                        1L, "2026-06", PayrollDeductionType.COMMERCIAL_DEBT, null, "Dette caisse", new BigDecimal("15000"), 77L));
        assertEquals(30, item.getPriorityOrder());
    }

    // ─── PayrollRunService ───────────────────────────────────────────────────
    @Test
    void proratedBaseSalaryComputesMidMonthStart() {
        StaffContract c = new StaffContract();
        c.setBaseSalary(new BigDecimal("150000"));
        c.setStartDate(LocalDate.of(2026, 6, 16));

        BigDecimal prorated = runService.computeProratedBaseSalary(
                c, LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 30));
        assertEquals(new BigDecimal("75000.00"), prorated);
    }

    @Test
    void payrollRunPrepareValidatePayAndSelfService() {
        StaffMember m = staffMember(1L, "EMP-001", "Jean Koffi");
        StaffContract c = new StaffContract();
        c.setId(9L);
        c.setJobRoleCode("COMMERCIAL");
        c.setBaseSalary(new BigDecimal("100000"));
        c.setStartDate(LocalDate.of(2026, 1, 1));

        PayrollDailyEarning earning = new PayrollDailyEarning();
        earning.setStaffMemberId(1L);
        earning.setNetVariable(new BigDecimal("20000"));
        earning.setStatus(PayrollEarningStatus.PROVISIONAL);

        PayrollSalaryAdvance adv = new PayrollSalaryAdvance();
        adv.setId(10L);
        adv.setAmount(new BigDecimal("30000"));
        adv.setStatus(PayrollAdvanceStatus.DISBURSED);

        PayrollStaffLoan loan = new PayrollStaffLoan();
        loan.setId(20L);
        loan.setRemainingAmount(new BigDecimal("25000"));
        loan.setStatus(PayrollLoanStatus.ACTIVE);
        PayrollStaffLoanInstallment inst = new PayrollStaffLoanInstallment();
        inst.setId(21L);
        inst.setInstallmentNumber(1);
        inst.setAmount(new BigDecimal("25000"));
        inst.setStatus(PayrollInstallmentStatus.PENDING);
        inst.setLoan(loan);

        PayrollDeductionItem debtItem = new PayrollDeductionItem();
        debtItem.setId(30L);
        debtItem.setDeductionType(PayrollDeductionType.COMMERCIAL_DEBT);
        debtItem.setLabel("Dette #77");
        debtItem.setAmount(new BigDecimal("80000")); // Exceeds remaining 65,000 -> capped at 65,000, carry 15,000!
        debtItem.setDebtDocumentId(77L);
        debtItem.setStatus(PayrollDeductionStatus.PENDING);

        when(staffDirectoryService.resolveAgencyScope(1L)).thenReturn(1L);
        when(runRepository.findByAgencyIdAndPayrollMonth(1L, "2026-06")).thenReturn(Optional.empty());
        when(staffDirectoryService.search(1L, StaffStatus.ACTIVE, null, null)).thenReturn(List.of(m));
        when(staffDirectoryService.getActiveContract(1L)).thenReturn(c);
        when(dailyEarningRepository.findByStaffMemberIdAndBusinessDateBetweenOrderByBusinessDateAsc(any(), any(), any()))
                .thenReturn(List.of(earning));
        when(advanceRepository.findByStaffMemberIdAndPayrollMonthAndStatusIn(eq(1L), eq("2026-06"), any()))
                .thenReturn(List.of(adv));
        when(loanInstallmentRepository.findDueForMemberAndMonth(1L, "2026-06", PayrollInstallmentStatus.PENDING))
                .thenReturn(List.of(inst));
        when(deductionRepository.findByStaffMemberIdAndPayrollMonthAndStatusOrderByPriorityOrderAscIdAsc(
                1L, "2026-06", PayrollDeductionStatus.PENDING)).thenReturn(List.of(debtItem));
        when(runRepository.save(any())).thenAnswer(inv -> {
            PayrollRun r = inv.getArgument(0);
            if (r.getId() == null) r.setId(50L);
            return r;
        });

        final PayrollPayslip[] capturedSlip = new PayrollPayslip[1];
        when(payslipRepository.save(any())).thenAnswer(inv -> {
            PayrollPayslip s = inv.getArgument(0);
            if (s.getId() == null) s.setId(500L);
            capturedSlip[0] = s;
            return s;
        });

        PayrollRun prepared = runService.prepare(1L, "2026-06", "Paie Juin");
        assertEquals(new BigDecimal("120000.00"), prepared.getTotalGross());
        assertEquals(new BigDecimal("120000.00"), prepared.getTotalDeductions());
        assertEquals(new BigDecimal("0.00"), prepared.getTotalNet());
        assertEquals(new BigDecimal("15000.00"), capturedSlip[0].getCarriedOverDeductions());

        // Dual control blocks self-validation
        when(runRepository.findById(50L)).thenReturn(Optional.of(prepared));
        assertThrows(CustomValidationException.class, () -> runService.validate(50L));

        // Different validator succeeds, freezes earnings, repays loan, settles debt
        when(userService.getCurrentUser()).thenReturn(userWithUsername("admin1"));
        when(payslipRepository.findByPayrollRunIdOrderByStaffFullNameAsc(50L)).thenReturn(List.of(capturedSlip[0]));
        when(adjustmentRepository.findByStaffMemberIdAndAppliedInRunIdIsNullAndTargetDateBetween(any(), any(), any()))
                .thenReturn(List.of());

        PayrollRun validated = runService.validate(50L);
        assertEquals(PayrollRunStatus.VALIDATED, validated.getStatus());
        assertEquals(PayrollEarningStatus.FROZEN, earning.getStatus());
        assertEquals(PayrollAdvanceStatus.DEDUCTED, adv.getStatus());
        assertEquals(PayrollLoanStatus.REPAID, loan.getStatus());
        verify(debtService).settleFromPayroll(eq(77L), eq(65000.0), any(), any());

        // Pay a slip with net 50,000 in 2 installments
        capturedSlip[0].setNetPayable(new BigDecimal("50000.00"));
        validated.setTotalNet(new BigDecimal("50000.00"));
        when(payslipRepository.findById(500L)).thenReturn(Optional.of(capturedSlip[0]));
        when(paymentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        PayrollPayment p1 = runService.payPayslip(500L, StaffPaymentMode.MOBILE_MONEY, new BigDecimal("20000"), "MM-1", "Acompte");
        assertEquals(new BigDecimal("20000.00"), p1.getAmount());
        assertEquals(PayrollPaymentStatus.PARTIAL, capturedSlip[0].getPaymentStatus());
        assertEquals(PayrollRunStatus.PARTIALLY_PAID, validated.getStatus());

        runService.payPayslip(500L, StaffPaymentMode.CASH, new BigDecimal("30000"), null, "Solde");
        assertEquals(PayrollPaymentStatus.PAID, capturedSlip[0].getPaymentStatus());
        assertEquals(PayrollRunStatus.PAID, validated.getStatus());

        // Self-service view (RG-28)
        when(staffDirectoryService.getMyProfile()).thenReturn(m);
        when(advanceRepository.findByStaffMemberIdOrderByIdDesc(1L)).thenReturn(List.of(adv));
        when(loanRepository.findByStaffMemberIdOrderByIdDesc(1L)).thenReturn(List.of(loan));
        when(payslipRepository.findByStaffMemberIdOrderByPayrollMonthDesc(1L)).thenReturn(List.of(capturedSlip[0]));
        PayrollRunService.MyRemunerationView self = runService.getMyRemuneration("2026-06");
        assertEquals("EMP-001", self.matricule());
        assertEquals(new BigDecimal("20000.00"), self.variableEarningsMtd());
    }

    // ─── StaffExitSettlementService ──────────────────────────────────────────
    @Test
    void exitSettlementFullLifecycleWithSixPointChecklist() {
        StaffMember m = staffMember(1L, "EMP-001", "Jean Koffi");
        when(staffDirectoryService.getById(1L)).thenReturn(m);
        when(exitSettlementRepository.save(any())).thenAnswer(inv -> {
            StaffExitSettlement s = inv.getArgument(0);
            if (s.getId() == null) s.setId(3L);
            return s;
        });

        StaffExitSettlement draft = exitService.createDraft(new StaffExitSettlementService.ExitSettlementCommand(
                1L, LocalDate.of(2026, 6, 30), "Démission",
                true, true, false, false, false, false,
                new BigDecimal("80000"), new BigDecimal("15000"), new BigDecimal("5000"),
                BigDecimal.ZERO, new BigDecimal("10000")));
        assertEquals(new BigDecimal("90000.00"), draft.getNetExitAmount());

        when(exitSettlementRepository.findById(3L)).thenReturn(Optional.of(draft));
        assertThrows(CustomValidationException.class, () -> exitService.validate(3L));

        exitService.updateChecklist(3L, new StaffExitSettlementService.ExitSettlementCommand(
                1L, LocalDate.of(2026, 6, 30), "Démission",
                true, true, true, true, true, true,
                new BigDecimal("80000"), new BigDecimal("15000"), new BigDecimal("5000"),
                new BigDecimal("10000"), new BigDecimal("10000")));
        assertEquals(new BigDecimal("100000.00"), draft.getNetExitAmount());

        StaffExitSettlement validated = exitService.validate(3L);
        assertEquals(StaffExitSettlementStatus.VALIDATED, validated.getStatus());
        verify(staffDirectoryService).markExited(1L, LocalDate.of(2026, 6, 30), "Démission");

        StaffExitSettlement paid = exitService.markPaid(3L);
        assertEquals(StaffExitSettlementStatus.PAID, paid.getStatus());
        assertNotNull(paid.getPaidAt());
    }

    private StaffMember staffMember(Long id, String matricule, String fullName) {
        StaffMember m = new StaffMember();
        m.setId(id);
        m.setAgencyId(1L);
        m.setMatricule(matricule);
        m.setFullName(fullName);
        m.setJobRoleCode("COMMERCIAL");
        m.setStatus(StaffStatus.ACTIVE);
        m.setState(State.ENABLED);
        return m;
    }

    private User userWithUsername(String username) {
        UserAccount acc = new UserAccount();
        acc.setUsername(username);
        User u = new User();
        u.setUserAccount(acc);
        return u;
    }
}
