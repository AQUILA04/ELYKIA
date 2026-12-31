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
import com.optimize.elykia.finance.domain.TreasuryMovementNature;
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
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
    @Mock private PayrollTreasuryGateway treasuryGateway;
    @Mock private PayrollMonthReadinessService monthReadiness;
    @Mock private PayrollSalaryExpenseService salaryExpense;
    @Mock private com.optimize.elykia.organization.application.StaffContractLifecycleService contractLifecycle;
    @Mock private com.optimize.common.securities.repository.UserRepository userRepository;
    @Mock private com.optimize.elykia.organization.infrastructure.persistence.CommercialAccountAssignmentRepository assignmentRepository;
    @Mock private com.optimize.elykia.commercialstock.api.CommercialStockFacade commercialStockFacade;
    @Mock private com.optimize.elykia.finance.infrastructure.persistence.CashGapRepository cashGapRepository;
    @Mock private com.optimize.elykia.sale.infrastructure.persistence.DebtDocumentRepository debtDocumentRepository;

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
                advanceRepository, loanRepository, deductionRepository, staffDirectoryService, userService, treasuryGateway, fixedClock);
        runService = new PayrollRunService(
                runRepository, payslipRepository, paymentRepository, dailyEarningRepository,
                adjustmentRepository, advanceRepository, loanInstallmentRepository, loanRepository,
                deductionRepository, staffDirectoryService, debtService, userService, treasuryGateway, fixedClock,
                monthReadiness, salaryExpense, scaleService,
                org.mockito.Mockito.mock(DailyEarningsVolumeService.class));
        exitService = new StaffExitSettlementService(
                exitSettlementRepository, staffDirectoryService, userService, treasuryGateway, fixedClock,
                contractLifecycle, loanRepository, userRepository, assignmentRepository,
                commercialStockFacade, cashGapRepository, debtDocumentRepository);

        lenient().when(userService.getCurrentUser()).thenReturn(userWithUsername("manager1"));
        lenient().when(salaryExpense.record(any(), any(), any(), any(), any(), any())).thenReturn(77L);
        lenient().when(staffDirectoryService.getActiveContract(any())).thenReturn(null);
        lenient().when(scaleRepository.findApplicableScales(any(), any(), any())).thenReturn(List.of());
        lenient().when(loanRepository.findByStaffMemberIdAndStatusOrderByIdDesc(any(), any())).thenReturn(List.of());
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
                        new BigDecimal("3.0"), BigDecimal.ZERO, BigDecimal.ZERO, null, null)), null);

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

    // ─── V2-P1 : acquisition au versement et reprises ────────────────────────
    @Test
    void frozenDayKeepsItsLinesAndReceivesACorrectionOnce() {
        StaffMember member = staffMember(1L, "EMP-001", "Jean Koffi");
        PayrollRoleScale scale = new PayrollRoleScale();
        scale.setStatus(PayrollScaleStatus.ACTIVE);
        PayrollScaleRule rule = new PayrollScaleRule();
        rule.setActivityType(PayrollActivityType.CREDIT_SALE);
        rule.setCalcMode(PayrollCalcMode.PERCENTAGE);
        rule.setRatePercent(new BigDecimal("2.0"));
        rule.setMinThreshold(BigDecimal.ZERO);
        scale.addRule(rule);
        LocalDate day = LocalDate.of(2026, 6, 10);
        when(staffDirectoryService.getById(1L)).thenReturn(member);
        when(scaleRepository.findApplicableScales(any(), any(), any())).thenReturn(List.of(scale));
        when(dailyEarningRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        PayrollDailyEarning frozen = new PayrollDailyEarning();
        frozen.setStaffMemberId(1L);
        frozen.setBusinessDate(day);
        frozen.setStatus(PayrollEarningStatus.FROZEN);
        frozen.setGrossVariable(new BigDecimal("2000"));
        frozen.setNetVariable(new BigDecimal("2000"));
        frozen.addLine(line(PayrollActivityType.CREDIT_SALE, "100000", "2000", "0", "2000"));

        // La vente est annulée après paiement : aucune vente ne reste sur la journée
        var cancelled = new DailyEarningsCalculator.ComputeDailyEarningCommand(
                1L, day, "com01", "SOURCES-" + day, Map.of(), Map.of());
        dailyEarningsCalculator.correctFrozenDay(frozen, cancelled);
        dailyEarningsCalculator.correctFrozenDay(frozen, cancelled);

        assertEquals(2, frozen.getLines().size());
        assertEquals(0, new BigDecimal("2000").compareTo(frozen.getLines().get(0).getEarnedAmount()));
        assertEquals(0, new BigDecimal("-2000").compareTo(frozen.getLines().get(1).getPayableAmount()));
        assertEquals(0, BigDecimal.ZERO.compareTo(frozen.getNetVariable()));
    }

    @Test
    void lateRateReplacesTheOrdinaryRateAndZeroFallsBackToIt() {
        StaffMember member = staffMember(1L, "EMP-001", "Chef");
        PayrollRoleScale scale = new PayrollRoleScale();
        scale.setStatus(PayrollScaleStatus.ACTIVE);
        PayrollScaleRule ordinary = percentRule(PayrollActivityType.CREDIT_RECOVERY, "1");
        PayrollScaleRule late = percentRule(PayrollActivityType.RM_LATE_RECOVERY, "2");
        scale.addRule(ordinary);
        scale.addRule(late);
        LocalDate day = LocalDate.of(2026, 6, 10);
        when(staffDirectoryService.getById(1L)).thenReturn(member);
        when(scaleRepository.findApplicableScales(any(), any(), any())).thenReturn(List.of(scale));
        when(dailyEarningRepository.findByStaffMemberIdAndBusinessDate(1L, day)).thenReturn(Optional.empty());
        when(dailyEarningRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        var command = new DailyEarningsCalculator.ComputeDailyEarningCommand(1L, day, "chef", "SOURCES",
                Map.of(PayrollActivityType.RM_LATE_RECOVERY, new BigDecimal("20000")), Map.of());

        // 20 000 en retard à 2 % : 400, et non 600
        assertEquals(new BigDecimal("400.00"),
                dailyEarningsCalculator.computeForDay(command).getGrossVariable());

        late.setRatePercent(BigDecimal.ZERO);
        assertEquals(new BigDecimal("200.00"),
                dailyEarningsCalculator.computeForDay(command).getGrossVariable());
    }

    @Test
    void contractRatesForTheCommercialAndUnpaidMembershipWhenNoSale() {
        PayrollRoleScale scale = new PayrollRoleScale();
        scale.addRule(percentRule(PayrollActivityType.CREDIT_RECOVERY, "2"));
        scale.addRule(percentRule(PayrollActivityType.RM_SHARED_RECOVERY, "0.25"));
        scale.addRule(percentRule(PayrollActivityType.TONTINE_COLLECTION, "1"));
        PayrollScaleRule fee = percentRule(PayrollActivityType.MEMBERSHIP_FEE, "0");
        fee.setCalcMode(PayrollCalcMode.FLAT_PER_OP);
        fee.setFlatAmount(new BigDecimal("50"));
        scale.addRule(fee);
        StaffMember member = staffMember(1L, "EMP-001", "Commercial");
        LocalDate day = LocalDate.of(2026, 6, 10);
        when(staffDirectoryService.getById(1L)).thenReturn(member);
        when(scaleRepository.findApplicableScales(any(), any(), any())).thenReturn(List.of(scale));
        when(dailyEarningRepository.findByStaffMemberIdAndBusinessDate(1L, day)).thenReturn(Optional.empty());
        when(dailyEarningRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // Sans taux « en ligne », la cotisation payée en ligne compte à 1 % : 100 + 40 + 50 + 3 carnets.
        var command = new DailyEarningsCalculator.ComputeDailyEarningCommand(1L, day, "com", "SOURCES",
                Map.of(PayrollActivityType.CREDIT_RECOVERY, new BigDecimal("5000"),
                        PayrollActivityType.RM_SHARED_RECOVERY, new BigDecimal("16000"),
                        PayrollActivityType.TONTINE_ONLINE, new BigDecimal("5000"),
                        PayrollActivityType.MEMBERSHIP_FEE, new BigDecimal("600")),
                Map.of(PayrollActivityType.MEMBERSHIP_FEE, 3));
        assertEquals(new BigDecimal("340.00"),
                dailyEarningsCalculator.computeForDay(command).getGrossVariable());

        scale.addRule(percentRule(PayrollActivityType.TONTINE_ONLINE, "0.5"));
        assertEquals(new BigDecimal("315.00"),
                dailyEarningsCalculator.computeForDay(command).getGrossVariable());
    }

    private static PayrollScaleRule percentRule(PayrollActivityType type, String rate) {
        PayrollScaleRule rule = new PayrollScaleRule();
        rule.setActivityType(type);
        rule.setCalcMode(PayrollCalcMode.PERCENTAGE);
        rule.setRatePercent(new BigDecimal(rate));
        rule.setMinThreshold(BigDecimal.ZERO);
        return rule;
    }

    @Test
    void reversalLargerThanThePayIsCarriedToTheNextMonth() {
        StaffMember m = staffMember(1L, "EMP-001", "Jean Koffi");
        StaffContract c = fullMonthContract(1000);
        PayrollRun prepared = prepareRun(m, c);
        PayrollDailyEarning may = new PayrollDailyEarning();
        may.setStaffMemberId(1L);
        may.setBusinessDate(LocalDate.of(2026, 5, 4));
        may.setStatus(PayrollEarningStatus.FROZEN);
        may.addLine(line(PayrollActivityType.CREDIT_SALE, "-100000", "-2000", "0", "0"));
        when(dailyEarningRepository.findByStaffMemberIdAndBusinessDateLessThanEqualOrderByBusinessDateAsc(any(), any()))
                .thenReturn(List.of(may));

        PayrollPayslip slip = capturedSlipOf(prepared, m, c);
        assertEquals(new BigDecimal("-2000.00"), slip.getVariableEarnings());
        assertEquals(0, BigDecimal.ZERO.compareTo(slip.getGrossTotal()));
        assertEquals(0, BigDecimal.ZERO.compareTo(slip.getNetPayable()));

        when(userService.getCurrentUser()).thenReturn(userWithUsername("admin1"));
        when(payslipRepository.findByPayrollRunIdOrderByStaffFullNameAsc(prepared.getId())).thenReturn(List.of(slip));
        runService.validate(prepared.getId());

        verify(deductionRepository).save(argThat(d -> "2026-07".equals(d.getPayrollMonth())
                && d.getAmount().compareTo(new BigDecimal("1000")) == 0));
        assertEquals(0, new BigDecimal("-2000").compareTo(may.getLines().get(0).getPaidAmount()));
    }

    @Test
    void pendingCommissionIsPaidOnlyOnceAcquired() {
        StaffMember m = staffMember(1L, "EMP-001", "Jean Koffi");
        StaffContract c = fullMonthContract(1000);
        PayrollRun prepared = prepareRun(m, c);
        PayrollDailyEarning may = new PayrollDailyEarning();
        may.setStaffMemberId(1L);
        may.setBusinessDate(LocalDate.of(2026, 5, 4));
        may.setStatus(PayrollEarningStatus.FROZEN);
        may.addLine(line(PayrollActivityType.TONTINE_COLLECTION, "10000", "100", "100", "0"));
        when(dailyEarningRepository.findByStaffMemberIdAndBusinessDateLessThanEqualOrderByBusinessDateAsc(any(), any()))
                .thenReturn(List.of(may));

        assertEquals(0, BigDecimal.ZERO.compareTo(capturedSlipOf(prepared, m, c).getVariableEarnings()));
        may.getLines().get(0).setPendingAmount(BigDecimal.ZERO);
        assertEquals(0, new BigDecimal("100").compareTo(may.getLines().get(0).getPayableAmount()));
    }

    private static com.optimize.elykia.payroll.domain.PayrollDailyEarningLine line(
            PayrollActivityType type, String base, String earned, String pending, String paid) {
        var line = new com.optimize.elykia.payroll.domain.PayrollDailyEarningLine();
        line.setActivityType(type);
        line.setBaseAmount(new BigDecimal(base));
        line.setAppliedRate(new BigDecimal("2"));
        line.setEarnedAmount(new BigDecimal(earned));
        line.setPendingAmount(new BigDecimal(pending));
        line.setPaidAmount(new BigDecimal(paid));
        return line;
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
        when(advanceRepository.lockById(10L)).thenReturn(Optional.of(adv));
        assertEquals(PayrollAdvanceStatus.REQUESTED, adv.getStatus());

        PayrollSalaryAdvance approved = deductionService.decideAdvance(10L, true);
        assertEquals(PayrollAdvanceStatus.APPROVED, approved.getStatus());

        PayrollSalaryAdvance disbursed = deductionService.disburseAdvance(10L, StaffPaymentMode.CASH);
        verify(treasuryGateway).disburse(eq(1L), eq(StaffPaymentMode.CASH), eq(new BigDecimal("30000.00")),
                eq(TreasuryMovementNature.PAYROLL_ADVANCE), any(), any(), any(), any(), any(), any());
        assertEquals(PayrollAdvanceStatus.DISBURSED, disbursed.getStatus());

        // Staff loan schedule with rounding carry on last installment
        when(loanRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        PayrollStaffLoan loan = deductionService.createLoan(
                new PayrollDeductionService.LoanCreateCommand(1L, new BigDecimal("100000"), 3, "2026-06", "Moto", StaffPaymentMode.CASH));
        assertEquals(3, loan.getInstallments().size());
        assertEquals(new BigDecimal("33333.33"), loan.getInstallments().get(0).getAmount());
        assertEquals(new BigDecimal("33333.34"), loan.getInstallments().get(2).getAmount());
        verify(treasuryGateway).disburse(eq(1L), eq(StaffPaymentMode.CASH), eq(new BigDecimal("100000.00")),
                eq(TreasuryMovementNature.PAYROLL_LOAN), any(), any(), any(), any(), any(), any());

        // Échéance > 50 % du salaire de base refusée
        assertThrows(CustomValidationException.class, () -> deductionService.createLoan(
                new PayrollDeductionService.LoanCreateCommand(1L, new BigDecimal("100000"), 1, "2026-06", "Trop", null)));

        // Ordered deduction item
        when(deductionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        PayrollDeductionItem item = deductionService.createDeduction(
                new PayrollDeductionService.DeductionCreateCommand(
                        1L, "2026-06", PayrollDeductionType.COMMERCIAL_DEBT, null, "Dette caisse", new BigDecimal("15000"), 77L));
        assertEquals(30, item.getPriorityOrder());
    }

    @Test
    void replayedSelfServiceAdvanceReturnsTheSameOne() {
        StaffMember m = new StaffMember();
        m.setId(1L);
        PayrollSalaryAdvance first = new PayrollSalaryAdvance();
        first.setId(42L);
        when(staffDirectoryService.getMyProfile()).thenReturn(m);
        when(advanceRepository.findByStaffMemberIdAndClientRequestId(1L, "adv-cle")).thenReturn(Optional.of(first));

        PayrollSalaryAdvance replay = deductionService.requestMyAdvance(
                "2026-06", new BigDecimal("25000"), "Urgence", "adv-cle");

        assertEquals(42L, replay.getId());
        org.mockito.Mockito.verify(advanceRepository, org.mockito.Mockito.never()).save(any());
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
        earning.addLine(line(PayrollActivityType.CREDIT_RECOVERY, "1000000", "20000", "0", "0"));
        earning.setBusinessDate(LocalDate.of(2026, 6, 10));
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
        when(dailyEarningRepository.findByStaffMemberIdAndBusinessDateLessThanEqualOrderByBusinessDateAsc(any(), any()))
                .thenReturn(List.of(earning));
        when(dailyEarningRepository.findByStaffMemberIdAndBusinessDateBetweenOrderByBusinessDateAsc(any(), any(), any()))
                .thenReturn(List.of(earning));
        when(staffDirectoryService.getById(1L)).thenReturn(m);
        when(advanceRepository.findByStaffMemberIdAndPayrollMonthLessThanEqualAndStatusInOrderByPayrollMonthAscIdAsc(
                eq(1L), eq("2026-06"), any())).thenReturn(List.of(adv));
        when(advanceRepository.findById(10L)).thenReturn(Optional.of(adv));
        when(loanInstallmentRepository.findDueForMemberAndMonth(1L, "2026-06", PayrollInstallmentStatus.PENDING))
                .thenReturn(List.of(inst));
        when(loanInstallmentRepository.findById(21L)).thenReturn(Optional.of(inst));
        when(deductionRepository
                .findByStaffMemberIdAndPayrollMonthLessThanEqualAndStatusOrderByPayrollMonthAscPriorityOrderAscIdAsc(
                        1L, "2026-06", PayrollDeductionStatus.PENDING)).thenReturn(List.of(debtItem));
        when(deductionRepository.findById(30L)).thenReturn(Optional.of(debtItem));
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
        when(runRepository.lockById(50L)).thenReturn(Optional.of(prepared));
        assertThrows(CustomValidationException.class, () -> runService.validate(50L));

        // Different validator succeeds, freezes earnings, repays loan, settles debt
        when(userService.getCurrentUser()).thenReturn(userWithUsername("admin1"));
        when(payslipRepository.findByPayrollRunIdOrderByStaffFullNameAsc(50L)).thenReturn(List.of(capturedSlip[0]));
        when(adjustmentRepository.findByStaffMemberIdAndAppliedInRunIdIsNullAndTargetDateLessThanEqual(any(), any()))
                .thenReturn(List.of());

        PayrollRun validated = runService.validate(50L);
        assertEquals(PayrollRunStatus.VALIDATED, validated.getStatus());
        assertEquals(PayrollEarningStatus.FROZEN, earning.getStatus());
        assertEquals(PayrollAdvanceStatus.DEDUCTED, adv.getStatus());
        assertEquals(PayrollLoanStatus.REPAID, loan.getStatus());
        verify(debtService).settleFromPayroll(eq(77L), argThat(a -> a.compareTo(new BigDecimal("65000")) == 0), any(), any());
        // Le reliquat de 15 000 est reporté sur le mois suivant, avec le même lien vers la dette
        assertEquals(PayrollDeductionStatus.PARTIAL_CARRY_OVER, debtItem.getStatus());
        verify(deductionRepository).save(argThat(d -> d != debtItem && "2026-07".equals(d.getPayrollMonth())
                && d.getAmount().compareTo(new BigDecimal("15000")) == 0 && Long.valueOf(77L).equals(d.getDebtDocumentId())
                && d.getStatus() == PayrollDeductionStatus.PENDING));

        // Pay a slip with net 50,000 in 2 installments
        capturedSlip[0].setNetPayable(new BigDecimal("50000.00"));
        validated.setTotalNet(new BigDecimal("50000.00"));
        when(payslipRepository.findById(500L)).thenReturn(Optional.of(capturedSlip[0]));
        when(payslipRepository.lockById(500L)).thenReturn(Optional.of(capturedSlip[0]));
        when(paymentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(treasuryGateway.disburse(any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn("MVT-1");

        PayrollPayment p1 = runService.payPayslip(500L, StaffPaymentMode.MOBILE_MONEY, new BigDecimal("20000"), "MM-1", "Acompte");
        assertEquals(new BigDecimal("20000.00"), p1.getAmount());
        assertEquals("MVT-1", p1.getTreasuryMovementRef());
        assertEquals(PayrollPaymentStatus.PARTIAL, capturedSlip[0].getPaymentStatus());
        assertEquals(PayrollRunStatus.PARTIALLY_PAID, validated.getStatus());
        assertEquals(77L, p1.getExpenseId());

        runService.payPayslip(500L, StaffPaymentMode.CASH, new BigDecimal("30000"), null, "Solde");
        assertEquals(PayrollPaymentStatus.PAID, capturedSlip[0].getPaymentStatus());
        assertEquals(PayrollRunStatus.PAID, validated.getStatus());
        verify(treasuryGateway, times(2)).disburse(eq(1L), any(), any(),
                eq(TreasuryMovementNature.PAYROLL_SALARY_PAYMENT), any(), any(), any(), any(), any(), any());

        // Self-service view (RG-28) : DTO uniquement, bulletins de campagnes validées seulement
        when(runRepository.findAllById(any())).thenReturn(List.of(validated));
        when(staffDirectoryService.getMyProfile()).thenReturn(m);
        when(advanceRepository.findByStaffMemberIdOrderByIdDesc(1L)).thenReturn(List.of(adv));
        when(loanRepository.findByStaffMemberIdOrderByIdDesc(1L)).thenReturn(List.of(loan));
        when(payslipRepository.findByStaffMemberIdOrderByPayrollMonthDesc(1L)).thenReturn(List.of(capturedSlip[0]));
        PayrollRunService.MyRemunerationView self = runService.getMyRemuneration("2026-06");
        assertEquals("EMP-001", self.matricule());
        assertEquals(new BigDecimal("20000.00"), self.variableEarningsMtd());
        assertEquals(1, self.payslips().size());

        // Une campagne seulement préparée reste invisible pour le collaborateur
        validated.setStatus(PayrollRunStatus.PREPARED);
        assertTrue(runService.getMyRemuneration("2026-06").payslips().isEmpty());
        assertTrue(self.scaleRules() != null);
    }

    @Test
    void partialDeductionsAreCarriedForwardNotLost() {
        StaffMember m = staffMember(1L, "EMP-001", "Jean Koffi");
        StaffContract c = fullMonthContract(100000);
        PayrollSalaryAdvance adv = advance(10L, "2026-06", "80000");
        PayrollStaffLoan loan = new PayrollStaffLoan();
        loan.setId(20L);
        loan.setRemainingAmount(new BigDecimal("90000"));
        loan.setStatus(PayrollLoanStatus.ACTIVE);
        PayrollStaffLoanInstallment i1 = installment(21L, loan, 1, "2026-06", "40000");
        PayrollStaffLoanInstallment i2 = installment(22L, loan, 2, "2026-07", "50000");
        loan.getInstallments().addAll(List.of(i1, i2));
        PayrollDeductionItem untouched = new PayrollDeductionItem();
        untouched.setId(30L);
        untouched.setDeductionType(PayrollDeductionType.OTHER);
        untouched.setLabel("Divers");
        untouched.setAmount(new BigDecimal("5000"));
        untouched.setStatus(PayrollDeductionStatus.PENDING);

        PayrollRun prepared = prepareRun(m, c);
        when(advanceRepository.findByStaffMemberIdAndPayrollMonthLessThanEqualAndStatusInOrderByPayrollMonthAscIdAsc(
                eq(1L), eq("2026-06"), any())).thenReturn(List.of(adv));
        when(advanceRepository.findById(10L)).thenReturn(Optional.of(adv));
        when(loanInstallmentRepository.findDueForMemberAndMonth(1L, "2026-06", PayrollInstallmentStatus.PENDING))
                .thenReturn(List.of(i1));
        when(loanInstallmentRepository.findById(21L)).thenReturn(Optional.of(i1));
        when(deductionRepository
                .findByStaffMemberIdAndPayrollMonthLessThanEqualAndStatusOrderByPayrollMonthAscPriorityOrderAscIdAsc(
                        1L, "2026-06", PayrollDeductionStatus.PENDING)).thenReturn(List.of(untouched));

        PayrollPayslip slip = capturedSlipOf(prepared, m, c);
        // brut 100 000 : avance 80 000 + échéance partielle 20 000 sur 40 000 ; autre retenue 5 000 non appliquée
        assertEquals(new BigDecimal("100000.00"), slip.getDeductionsTotal());
        assertEquals(new BigDecimal("25000"), slip.getCarriedOverDeductions().stripTrailingZeros().setScale(0));
        assertEquals(BigDecimal.ZERO.setScale(2), slip.getNetPayable());

        when(userService.getCurrentUser()).thenReturn(userWithUsername("admin1"));
        when(payslipRepository.findByPayrollRunIdOrderByStaffFullNameAsc(prepared.getId())).thenReturn(List.of(slip));
        when(adjustmentRepository.findByStaffMemberIdAndAppliedInRunIdIsNullAndTargetDateLessThanEqual(any(), any()))
                .thenReturn(List.of());
        runService.validate(prepared.getId());

        assertEquals(PayrollAdvanceStatus.DEDUCTED, adv.getStatus());
        assertEquals(PayrollInstallmentStatus.DEDUCTED, i1.getStatus());
        assertEquals(0, new BigDecimal("70000").compareTo(loan.getRemainingAmount()));
        assertEquals(0, new BigDecimal("70000").compareTo(i2.getAmount())); // 50 000 + reliquat 20 000
        assertEquals(PayrollLoanStatus.ACTIVE, loan.getStatus());
        assertEquals(PayrollDeductionStatus.PENDING, untouched.getStatus()); // reprise à la prochaine campagne
        verify(debtService, never()).settleFromPayroll(any(), any(), any(), any());
    }

    @Test
    void validationRefusedWhenDataChangedSincePreparation() {
        StaffMember m = staffMember(1L, "EMP-001", "Jean Koffi");
        StaffContract c = fullMonthContract(100000);
        PayrollRun prepared = prepareRun(m, c);
        PayrollPayslip slip = capturedSlipOf(prepared, m, c);

        // Un gain variable apparaît après la préparation
        PayrollDailyEarning late = new PayrollDailyEarning();
        late.setStaffMemberId(1L);
        late.setNetVariable(new BigDecimal("7000"));
        late.addLine(line(PayrollActivityType.CREDIT_RECOVERY, "350000", "7000", "0", "0"));
        late.setBusinessDate(LocalDate.of(2026, 6, 12));
        late.setStatus(PayrollEarningStatus.PROVISIONAL);
        when(dailyEarningRepository.findByStaffMemberIdAndBusinessDateLessThanEqualOrderByBusinessDateAsc(any(), any()))
                .thenReturn(List.of(late));
        when(userService.getCurrentUser()).thenReturn(userWithUsername("admin1"));
        when(payslipRepository.findByPayrollRunIdOrderByStaffFullNameAsc(prepared.getId())).thenReturn(List.of(slip));

        CustomValidationException ex = assertThrows(CustomValidationException.class,
                () -> runService.validate(prepared.getId()));
        assertTrue(ex.getMessage().contains("Régénérez"));
        assertEquals(PayrollRunStatus.PREPARED, prepared.getStatus());
        assertEquals(PayrollEarningStatus.PROVISIONAL, late.getStatus());
    }

    @Test
    void globalAndAgencyRunsCannotOverlap() {
        when(staffDirectoryService.resolveAgencyScope(null)).thenReturn(null);
        when(runRepository.existsByPayrollMonth("2026-06")).thenReturn(true);
        assertThrows(CustomValidationException.class, () -> runService.prepare(null, "2026-06", null));

        when(staffDirectoryService.resolveAgencyScope(1L)).thenReturn(1L);
        when(runRepository.existsByPayrollMonthAndAgencyIdIsNull("2026-06")).thenReturn(true);
        assertThrows(CustomValidationException.class, () -> runService.prepare(1L, "2026-06", null));
    }

    @Test
    void nobodyCanPayTheirOwnPayslip() {
        StaffMember m = staffMember(1L, "EMP-001", "Jean Koffi");
        m.setUserId(5L);
        User me = userWithUsername("jean");
        me.setId(5L);
        when(userService.getCurrentUser()).thenReturn(me);
        when(staffDirectoryService.getById(1L)).thenReturn(m);

        PayrollRun run = new PayrollRun();
        run.setId(50L);
        run.setStatus(PayrollRunStatus.VALIDATED);
        PayrollPayslip slip = new PayrollPayslip();
        slip.setId(500L);
        slip.setPayrollRunId(50L);
        slip.setStaffMemberId(1L);
        slip.setNetPayable(new BigDecimal("1000"));
        when(payslipRepository.findById(500L)).thenReturn(Optional.of(slip));
        when(payslipRepository.lockById(500L)).thenReturn(Optional.of(slip));
        when(runRepository.lockById(50L)).thenReturn(Optional.of(run));

        assertThrows(CustomValidationException.class,
                () -> runService.payPayslip(500L, StaffPaymentMode.CASH, null, null, null));
        verify(treasuryGateway, never()).disburse(any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void missingCurrentUserIsRefusedInsteadOfFallingBackToSystem() {
        when(userService.getCurrentUser()).thenReturn(null);
        when(staffDirectoryService.resolveAgencyScope(1L)).thenReturn(1L);
        when(staffDirectoryService.search(1L, StaffStatus.ACTIVE, null, null))
                .thenReturn(List.of(staffMember(1L, "EMP-001", "Jean Koffi")));
        assertThrows(CustomValidationException.class, () -> runService.prepare(1L, "2026-06", null));
    }

    private StaffContract fullMonthContract(long baseSalary) {
        StaffContract c = new StaffContract();
        c.setId(9L);
        c.setJobRoleCode("COMMERCIAL");
        c.setBaseSalary(BigDecimal.valueOf(baseSalary));
        c.setStartDate(LocalDate.of(2026, 1, 1));
        return c;
    }

    private PayrollSalaryAdvance advance(Long id, String month, String amount) {
        PayrollSalaryAdvance a = new PayrollSalaryAdvance();
        a.setId(id);
        a.setStaffMemberId(1L);
        a.setPayrollMonth(month);
        a.setAmount(new BigDecimal(amount));
        a.setStatus(PayrollAdvanceStatus.DISBURSED);
        return a;
    }

    private PayrollStaffLoanInstallment installment(Long id, PayrollStaffLoan loan, int n, String month, String amount) {
        PayrollStaffLoanInstallment i = new PayrollStaffLoanInstallment();
        i.setId(id);
        i.setLoan(loan);
        i.setInstallmentNumber(n);
        i.setDueMonth(month);
        i.setAmount(new BigDecimal(amount));
        i.setStatus(PayrollInstallmentStatus.PENDING);
        return i;
    }

    private final PayrollPayslip[] lastSlip = new PayrollPayslip[1];

    /** Prépare une campagne agence 1 / 2026-06 pour un collaborateur (hors retenues, stubbées par le test). */
    private PayrollRun prepareRun(StaffMember m, StaffContract c) {
        when(staffDirectoryService.resolveAgencyScope(1L)).thenReturn(1L);
        when(staffDirectoryService.search(1L, StaffStatus.ACTIVE, null, null)).thenReturn(List.of(m));
        when(staffDirectoryService.getActiveContract(1L)).thenReturn(c);
        lenient().when(staffDirectoryService.getById(1L)).thenReturn(m);
        when(dailyEarningRepository.findByStaffMemberIdAndBusinessDateLessThanEqualOrderByBusinessDateAsc(any(), any()))
                .thenReturn(List.of());
        when(runRepository.save(any())).thenAnswer(inv -> {
            PayrollRun r = inv.getArgument(0);
            if (r.getId() == null) r.setId(50L);
            return r;
        });
        when(payslipRepository.save(any())).thenAnswer(inv -> {
            PayrollPayslip s = inv.getArgument(0);
            if (s.getId() == null) s.setId(500L);
            lastSlip[0] = s;
            return s;
        });
        PayrollRun run = new PayrollRun();
        run.setId(50L);
        run.setPayrollMonth("2026-06");
        run.setAgencyId(1L);
        run.setPeriodStart(LocalDate.of(2026, 6, 1));
        run.setPeriodEnd(LocalDate.of(2026, 6, 30));
        run.setStatus(PayrollRunStatus.PREPARED);
        run.setPreparedBy("manager1");
        lenient().when(runRepository.lockById(50L)).thenReturn(Optional.of(run));
        return run;
    }

    /** Génère le bulletin via {@code prepare} (les stubs de retenues doivent être posés avant l'appel). */
    private PayrollPayslip capturedSlipOf(PayrollRun ignored, StaffMember m, StaffContract c) {
        runService.prepare(1L, "2026-06", null);
        return lastSlip[0];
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
        when(loanRepository.findByStaffMemberIdAndStatusOrderByIdDesc(1L, PayrollLoanStatus.ACTIVE))
                .thenReturn(List.of(new PayrollStaffLoan()));
        assertThrows(CustomValidationException.class, () -> exitService.validate(3L));

        when(loanRepository.findByStaffMemberIdAndStatusOrderByIdDesc(1L, PayrollLoanStatus.ACTIVE))
                .thenReturn(List.of());
        when(exitSettlementRepository.lockById(3L)).thenReturn(Optional.of(draft));
        exitService.updateChecklist(3L, new StaffExitSettlementService.ExitSettlementCommand(
                1L, LocalDate.of(2026, 6, 30), "Démission",
                true, true, true, true, true, true,
                new BigDecimal("80000"), new BigDecimal("15000"), new BigDecimal("5000"),
                new BigDecimal("10000"), new BigDecimal("10000")));
        assertEquals(new BigDecimal("100000.00"), draft.getNetExitAmount());

        StaffExitSettlement validated = exitService.validate(3L);
        assertEquals(StaffExitSettlementStatus.VALIDATED, validated.getStatus());
        verify(staffDirectoryService).markExited(1L, LocalDate.of(2026, 6, 30), "Démission");

        StaffExitSettlement paid = exitService.markPaid(3L, StaffPaymentMode.CASH);
        verify(treasuryGateway).disburse(eq(1L), eq(StaffPaymentMode.CASH), eq(new BigDecimal("100000.00")),
                eq(TreasuryMovementNature.PAYROLL_SALARY_PAYMENT), any(), any(), any(), any(), any(), any());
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
