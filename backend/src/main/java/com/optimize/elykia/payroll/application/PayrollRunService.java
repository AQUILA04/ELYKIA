package com.optimize.elykia.payroll.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.finance.domain.TreasuryMovementNature;
import com.optimize.elykia.organization.application.StaffDirectoryService;
import com.optimize.elykia.organization.domain.StaffContract;
import com.optimize.elykia.organization.domain.StaffMember;
import com.optimize.elykia.organization.domain.StaffPaymentMode;
import com.optimize.elykia.organization.domain.StaffStatus;
import com.optimize.elykia.payroll.domain.PayrollAdvanceStatus;
import com.optimize.elykia.payroll.domain.PayrollDailyEarning;
import com.optimize.elykia.payroll.domain.PayrollDailyEarningLine;
import com.optimize.elykia.payroll.domain.PayrollDeductionItem;
import com.optimize.elykia.payroll.domain.PayrollDeductionStatus;
import com.optimize.elykia.payroll.domain.PayrollDeductionType;
import com.optimize.elykia.payroll.domain.PayrollEarningAdjustment;
import com.optimize.elykia.payroll.domain.PayrollEarningStatus;
import com.optimize.elykia.payroll.domain.PayrollInstallmentStatus;
import com.optimize.elykia.payroll.domain.PayrollLoanStatus;
import com.optimize.elykia.payroll.domain.PayrollPayment;
import com.optimize.elykia.payroll.domain.PayrollPaymentStatus;
import com.optimize.elykia.payroll.domain.PayrollPayslip;
import com.optimize.elykia.payroll.domain.PayrollPayslipLine;
import com.optimize.elykia.payroll.domain.PayrollPayslipLineType;
import com.optimize.elykia.payroll.domain.PayrollRun;
import com.optimize.elykia.payroll.domain.PayrollRunStatus;
import com.optimize.elykia.payroll.domain.PayrollSalaryAdvance;
import com.optimize.elykia.payroll.domain.PayrollStaffLoan;
import com.optimize.elykia.payroll.domain.PayrollStaffLoanInstallment;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollDailyEarningRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollDeductionItemRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollEarningAdjustmentRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollPaymentRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollPayslipRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollRunRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollSalaryAdvanceRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollStaffLoanInstallmentRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollStaffLoanRepository;
import com.optimize.elykia.sale.application.DebtService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PayrollRunService {

    private final PayrollRunRepository runRepository;
    private final PayrollPayslipRepository payslipRepository;
    private final PayrollPaymentRepository paymentRepository;
    private final PayrollDailyEarningRepository dailyEarningRepository;
    private final PayrollEarningAdjustmentRepository adjustmentRepository;
    private final PayrollSalaryAdvanceRepository advanceRepository;
    private final PayrollStaffLoanInstallmentRepository loanInstallmentRepository;
    private final PayrollStaffLoanRepository loanRepository;
    private final PayrollDeductionItemRepository deductionRepository;
    private final StaffDirectoryService staffDirectoryService;
    private final DebtService debtService;
    private final UserService userService;
    private final PayrollTreasuryGateway treasuryGateway;
    private final Clock clock;
    private final PayrollMonthReadinessService monthReadiness;
    private final PayrollSalaryExpenseService salaryExpense;
    private final CommissionScaleService commissionScaleService;
    private final DailyEarningsVolumeService earningsVolumes;

    public List<PayrollRun> listRuns(Long agencyId) {
        Long scopedAgency = staffDirectoryService.resolveAgencyScope(agencyId);
        if (scopedAgency != null) {
            return runRepository.findByAgencyIdOrderByPayrollMonthDesc(scopedAgency);
        }
        return runRepository.findAllByOrderByPayrollMonthDescIdDesc();
    }

    public PayrollRun getRun(Long runId) {
        PayrollRun run = runRepository.findById(runId)
                .orElseThrow(() -> new ResourceNotFoundException("Campagne de paie introuvable."));
        if (run.getAgencyId() != null) {
            staffDirectoryService.assertAgencyAccess(run.getAgencyId());
        }
        return run;
    }

    public List<PayrollPayslip> listPayslips(Long runId) {
        getRun(runId);
        return payslipRepository.findByPayrollRunIdOrderByStaffFullNameAsc(runId);
    }

    public List<PayrollPayment> listPayments(Long runId) {
        getRun(runId);
        return paymentRepository.findByPayrollRunIdOrderByPaidAtDesc(runId);
    }

    /**
     * Prépare une campagne de paie mensuelle : prorata salaire fixe + variable + retenues ordonnées
     * avec plafonnement (net >= 0 et report du surplus).
     */
    @Transactional
    public PayrollRun prepare(Long agencyId, String payrollMonth, String notes) {
        Long scopedAgency = staffDirectoryService.resolveAgencyScope(agencyId);
        YearMonth ym = StringUtils.hasText(payrollMonth) ? YearMonth.parse(payrollMonth.trim()) : YearMonth.now(clock);
        String monthStr = ym.toString();

        if (runRepository.findByAgencyIdAndPayrollMonth(scopedAgency, monthStr).isPresent()) {
            throw new CustomValidationException("Une campagne de paie existe déjà pour le mois " + monthStr + ".");
        }
        // Une campagne globale et une campagne d'agence ne doivent jamais se chevaucher (double paie).
        if (scopedAgency == null && runRepository.existsByPayrollMonth(monthStr)) {
            throw new CustomValidationException("Des campagnes par agence existent déjà pour " + monthStr
                    + " : une campagne globale ferait payer deux fois les mêmes collaborateurs.");
        }
        if (scopedAgency != null && runRepository.existsByPayrollMonthAndAgencyIdIsNull(monthStr)) {
            throw new CustomValidationException("Une campagne globale existe déjà pour " + monthStr
                    + " : elle couvre déjà les collaborateurs de cette agence.");
        }

        monthReadiness.assertReady(scopedAgency, ym);

        LocalDate periodStart = ym.atDay(1);
        LocalDate periodEnd = ym.atEndOfMonth();
        List<StaffMember> staff = staffDirectoryService.search(scopedAgency, StaffStatus.ACTIVE, null, null);
        if (staff.isEmpty()) {
            throw new CustomValidationException("Aucun collaborateur actif trouvé pour préparer cette campagne.");
        }

        PayrollRun run = new PayrollRun();
        run.setReference("PAY-" + monthStr.replace("-", "") + "-" + (scopedAgency != null ? "AG" + scopedAgency : "ALL"));
        run.setAgencyId(scopedAgency);
        run.setPayrollMonth(monthStr);
        run.setPeriodStart(periodStart);
        run.setPeriodEnd(periodEnd);
        run.setStatus(PayrollRunStatus.PREPARED);
        run.setPreparedBy(currentUsername());
        run.setPreparedAt(LocalDateTime.now(clock));
        run.setNotes(notes);
        run.setState(State.ENABLED);
        run = runRepository.save(run);

        return buildPayslipsAndTotals(run, staff);
    }

    /**
     * Régénère les bulletins d'une campagne encore « préparée » (données modifiées depuis la préparation :
     * gains recalculés, retenues ajoutées…). Celui qui régénère devient le préparateur (double contrôle).
     */
    @Transactional
    public PayrollRun refresh(Long runId) {
        PayrollRun run = lockRun(runId);
        if (run.getStatus() != PayrollRunStatus.PREPARED) {
            throw new CustomValidationException("Seule une campagne préparée peut être régénérée.");
        }
        monthReadiness.assertReady(run.getAgencyId(), YearMonth.parse(run.getPayrollMonth()));
        List<PayrollPayslip> existing = payslipRepository.findByPayrollRunIdOrderByStaffFullNameAsc(run.getId());
        payslipRepository.deleteAll(existing);
        payslipRepository.flush();
        List<StaffMember> staff = staffDirectoryService.search(run.getAgencyId(), StaffStatus.ACTIVE, null, null);
        if (staff.isEmpty()) {
            throw new CustomValidationException("Aucun collaborateur actif trouvé pour régénérer cette campagne.");
        }
        run.setPreparedBy(currentUsername());
        run.setPreparedAt(LocalDateTime.now(clock));
        return buildPayslipsAndTotals(run, staff);
    }

    private PayrollRun buildPayslipsAndTotals(PayrollRun run, List<StaffMember> staff) {
        BigDecimal totalGross = BigDecimal.ZERO;
        BigDecimal totalDeductions = BigDecimal.ZERO;
        BigDecimal totalNet = BigDecimal.ZERO;
        for (StaffMember member : staff) {
            PayrollPayslip slip = buildPayslip(run, member, run.getPeriodStart(), run.getPeriodEnd());
            payslipRepository.save(slip);
            totalGross = totalGross.add(slip.getGrossTotal());
            totalDeductions = totalDeductions.add(slip.getDeductionsTotal());
            totalNet = totalNet.add(slip.getNetPayable());
        }
        run.setStaffCount(staff.size());
        run.setTotalGross(totalGross.setScale(2, RoundingMode.HALF_UP));
        run.setTotalDeductions(totalDeductions.setScale(2, RoundingMode.HALF_UP));
        run.setTotalNet(totalNet.setScale(2, RoundingMode.HALF_UP));
        return runRepository.save(run);
    }

    /**
     * Valide et fige la campagne de paie avec double contrôle (CH-22 = B : préparateur != valideur).
     * Les bulletins sont recalculés à blanc : si les données ont bougé depuis la préparation, la validation
     * est refusée (régénérer la campagne) pour que ce qui est retenu corresponde exactement au bulletin.
     */
    @Transactional
    public PayrollRun validate(Long runId) {
        PayrollRun run = lockRun(runId);
        if (run.getStatus() != PayrollRunStatus.PREPARED) {
            throw new CustomValidationException("Seule une campagne préparée peut être validée.");
        }
        String validator = currentUsername();
        if (validator.equalsIgnoreCase(run.getPreparedBy())) {
            throw new CustomValidationException(
                    "Double contrôle requis : la personne qui valide la paie doit être différente du préparateur (" + run.getPreparedBy() + ").");
        }

        LocalDateTime now = LocalDateTime.now(clock);
        List<PayrollPayslip> payslips = payslipRepository.findByPayrollRunIdOrderByStaffFullNameAsc(run.getId());
        List<String> stale = new ArrayList<>();
        for (PayrollPayslip slip : payslips) {
            StaffMember member = staffDirectoryService.getById(slip.getStaffMemberId());
            PayrollPayslip fresh = buildPayslip(run, member, run.getPeriodStart(), run.getPeriodEnd());
            if (!sameFigures(slip, fresh)) {
                stale.add(slip.getStaffFullName());
            }
        }
        if (!stale.isEmpty()) {
            throw new CustomValidationException("Les données ont changé depuis la préparation pour : "
                    + String.join(", ", stale) + ". Régénérez la campagne avant de la valider.");
        }
        for (PayrollPayslip slip : payslips) {
            freezeEarningsAndApplyDeductions(run, slip, now);
        }

        run.setStatus(PayrollRunStatus.VALIDATED);
        run.setValidatedBy(validator);
        run.setValidatedAt(now);
        return runRepository.save(run);
    }

    private static boolean sameFigures(PayrollPayslip a, PayrollPayslip b) {
        return a.getGrossTotal().compareTo(b.getGrossTotal()) == 0
                && a.getVariableEarnings().compareTo(b.getVariableEarnings()) == 0
                && a.getDeductionsTotal().compareTo(b.getDeductionsTotal()) == 0
                && a.getCarriedOverDeductions().compareTo(b.getCarriedOverDeductions()) == 0
                && a.getNetPayable().compareTo(b.getNetPayable()) == 0;
    }

    @Transactional
    public PayrollPayment payPayslip(
            Long payslipId,
            StaffPaymentMode paymentMode,
            BigDecimal amount,
            String externalReference,
            String notes) {
        PayrollPayslip unlocked = payslipRepository.findById(payslipId)
                .orElseThrow(() -> new ResourceNotFoundException("Bulletin de paie introuvable."));
        // Ordre de verrouillage constant (campagne puis bulletin) pour éviter les interblocages.
        PayrollRun run = lockRun(unlocked.getPayrollRunId());
        PayrollPayslip slip = payslipRepository.lockById(payslipId)
                .orElseThrow(() -> new ResourceNotFoundException("Bulletin de paie introuvable."));
        if (run.getStatus() != PayrollRunStatus.VALIDATED && run.getStatus() != PayrollRunStatus.PARTIALLY_PAID) {
            throw new CustomValidationException("La campagne doit être validée avant de décaisser un bulletin.");
        }
        assertNotOwnPayslip(slip);
        BigDecimal remaining = slip.getNetPayable().subtract(slip.getPaidAmount());
        if (remaining.signum() <= 0) {
            throw new CustomValidationException("Ce bulletin est déjà intégralement payé.");
        }
        BigDecimal toPay = (amount != null && amount.signum() > 0) ? amount.setScale(2, RoundingMode.HALF_UP) : remaining;
        if (toPay.compareTo(remaining) > 0) {
            throw new CustomValidationException("Le montant saisi dépasse le net restant à payer (" + remaining + ").");
        }

        StaffPaymentMode mode = paymentMode != null ? paymentMode : StaffPaymentMode.CASH;
        String actor = currentUsername();
        LocalDateTime now = LocalDateTime.now(clock);

        PayrollPayment payment = new PayrollPayment();
        payment.setPayslipId(slip.getId());
        payment.setPayrollRunId(run.getId());
        payment.setStaffMemberId(slip.getStaffMemberId());
        payment.setAgencyId(slip.getAgencyId());
        payment.setPaymentMode(mode);
        payment.setAmount(toPay);
        payment.setExternalReference(externalReference);
        payment.setPaidBy(actor);
        payment.setPaidAt(now);
        payment.setNotes(notes);
        payment = paymentRepository.save(payment);

        // Sortie de trésorerie (contrôle des fonds inclus) : en cas d'échec, toute la transaction est annulée.
        payment.setTreasuryMovementRef(treasuryGateway.disburse(
                slip.getAgencyId(), mode, toPay, TreasuryMovementNature.PAYROLL_SALARY_PAYMENT,
                "PAYROLL_PAYMENT", "payroll-payment-" + payment.getId(), slip.getAuthenticityCode(),
                "Paie " + run.getReference() + " - " + slip.getStaffFullName(), actor,
                LocalDate.now(clock)));
        payment = paymentRepository.save(payment);
        payment.setExpenseId(salaryExpense.record(
                slip.getAgencyId(), slip.getStaffMemberId(), slip.getStaffFullName(),
                run.getPayrollMonth(), toPay, payment.getId()));
        payment = paymentRepository.save(payment);

        slip.setPaidAmount(slip.getPaidAmount().add(toPay).setScale(2, RoundingMode.HALF_UP));
        slip.setPaymentStatus(slip.getPaidAmount().compareTo(slip.getNetPayable()) >= 0
                ? PayrollPaymentStatus.PAID
                : PayrollPaymentStatus.PARTIAL);
        payslipRepository.save(slip);

        run.setTotalPaid(run.getTotalPaid().add(toPay).setScale(2, RoundingMode.HALF_UP));
        run.setStatus(run.getTotalPaid().compareTo(run.getTotalNet()) >= 0
                ? PayrollRunStatus.PAID
                : PayrollRunStatus.PARTIALLY_PAID);
        runRepository.save(run);
        return payment;
    }

    /** Personne ne décaisse son propre bulletin. */
    private void assertNotOwnPayslip(PayrollPayslip slip) {
        StaffMember member = staffDirectoryService.getById(slip.getStaffMemberId());
        User me = userService.getCurrentUser();
        if (member != null && member.getUserId() != null && me != null && member.getUserId().equals(me.getId())) {
            throw new CustomValidationException("Vous ne pouvez pas décaisser votre propre bulletin de paie.");
        }
    }

    /**
     * Espace self-service rémunération (RG-28 : strictement filtré sur le collaborateur connecté).
     * Retourne des vues dédiées (pas d'entités JPA) et uniquement les bulletins de campagnes validées.
     */
    public MyRemunerationView getMyRemuneration(String payrollMonth) {
        StaffMember me = staffDirectoryService.getMyProfile();
        YearMonth ym = StringUtils.hasText(payrollMonth) ? YearMonth.parse(payrollMonth.trim()) : YearMonth.now(clock);
        StaffContract activeContract = staffDirectoryService.getActiveContract(me.getId());
        List<PayrollDailyEarning> dailyEarnings = dailyEarningRepository
                .findByStaffMemberIdAndBusinessDateBetweenOrderByBusinessDateAsc(
                        me.getId(), ym.atDay(1), ym.atEndOfMonth());
        BigDecimal variableMtd = dailyEarnings.stream()
                .map(PayrollDailyEarning::getNetVariable)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        List<PayrollSalaryAdvance> advances = advanceRepository.findByStaffMemberIdOrderByIdDesc(me.getId());
        List<PayrollStaffLoan> loans = loanRepository.findByStaffMemberIdOrderByIdDesc(me.getId());
        List<PayrollPayslip> allPayslips = payslipRepository.findByStaffMemberIdOrderByPayrollMonthDesc(me.getId());

        Set<Long> runIds = allPayslips.stream().map(PayrollPayslip::getPayrollRunId).collect(Collectors.toSet());
        Map<Long, PayrollRun> runsById = runIds.isEmpty()
                ? Map.of()
                : runRepository.findAllById(runIds).stream().collect(Collectors.toMap(PayrollRun::getId, Function.identity()));
        List<PayrollPayslip> visiblePayslips = allPayslips.stream()
                .filter(p -> {
                    PayrollRun r = runsById.get(p.getPayrollRunId());
                    return r != null && r.getStatus() != PayrollRunStatus.DRAFT && r.getStatus() != PayrollRunStatus.PREPARED;
                })
                .toList();

        return new MyRemunerationView(
                me.getId(),
                me.getMatricule(),
                me.getFullName(),
                ym.toString(),
                activeContract != null ? activeContract.getBaseSalary() : BigDecimal.ZERO,
                variableMtd,
                dailyEarnings.stream().map(PayrollDailyEarning::getPendingAmount)
                        .reduce(BigDecimal.ZERO, BigDecimal::add),
                dailyEarnings.stream().map(MyDailyEarningView::of).toList(),
                advances.stream().map(MyAdvanceView::of).toList(),
                loans.stream().map(MyLoanView::of).toList(),
                visiblePayslips.stream().map(MyPayslipView::of).toList(),
                myScaleRules(me, activeContract),
                LocalDate.now(clock),
                earningsVolumes.volumesForDay(me, LocalDate.now(clock))
        );
    }

    public PayrollPayslip requireVisibleOwnPayslip(Long payslipId) {
        StaffMember me = staffDirectoryService.getMyProfile();
        PayrollPayslip slip = payslipRepository.findById(payslipId)
                .orElseThrow(() -> new ResourceNotFoundException("Bulletin de paie introuvable."));
        if (!me.getId().equals(slip.getStaffMemberId())) {
            throw new ResourceNotFoundException("Bulletin de paie introuvable.");
        }
        PayrollRun run = runRepository.findById(slip.getPayrollRunId())
                .orElseThrow(() -> new ResourceNotFoundException("Bulletin de paie introuvable."));
        if (run.getStatus() == PayrollRunStatus.DRAFT || run.getStatus() == PayrollRunStatus.PREPARED) {
            throw new ResourceNotFoundException("Bulletin de paie introuvable.");
        }
        return slip;
    }

    private List<MyScaleRuleView> myScaleRules(StaffMember me, StaffContract activeContract) {
        String roleCode = activeContract != null ? activeContract.getJobRoleCode() : me.getJobRoleCode();
        LocalDate today = LocalDate.now(clock);
        var scale = commissionScaleService.resolveEffectiveScale(roleCode, me.getAgencyId(), today).orElse(null);
        if (scale == null) {
            return List.of();
        }
        Map<com.optimize.elykia.payroll.domain.PayrollActivityType, com.optimize.elykia.payroll.domain.PayrollContractRateOverride> overrides =
                activeContract != null
                        ? commissionScaleService.activeOverrides(activeContract.getId(), today).stream()
                        .collect(Collectors.toMap(
                                com.optimize.elykia.payroll.domain.PayrollContractRateOverride::getActivityType,
                                Function.identity(),
                                (a, b) -> a))
                        : Map.of();
        List<MyScaleRuleView> rules = new ArrayList<>();
        for (var rule : scale.getRules()) {
            if (!rule.isActive()) {
                continue;
            }
            var override = overrides.get(rule.getActivityType());
            rules.add(new MyScaleRuleView(
                    scale.getCode(),
                    rule.getActivityType().name(),
                    rule.getCalcMode().name(),
                    rule.getRatePercent(),
                    rule.getFlatAmount(),
                    rule.getMinThreshold(),
                    rule.getMaxCap(),
                    override != null ? override.getOverrideRate() : null,
                    override != null ? override.getOverrideFlat() : null,
                    true));
        }
        return rules;
    }

    // ─── Calcul des bulletins ────────────────────────────────────────────────

    private enum PlanKind { ADVANCE, LOAN_INSTALLMENT, DEDUCTION_ITEM }

    /** Une retenue prévue : part appliquée (plafonnée par le disponible) et part reportée. */
    private record DeductionPlan(
            PlanKind kind,
            Long sourceId,
            String code,
            String label,
            BigDecimal apply,
            BigDecimal carry) {}

    /**
     * Ordonne les retenues d'un collaborateur pour un mois (avances, échéances de prêt, autres retenues) et
     * plafonne chacune au disponible restant. Inclut les reports des mois précédents (mois <= mois courant).
     */
    private List<DeductionPlan> planDeductions(Long staffMemberId, String month, BigDecimal gross) {
        List<DeductionPlan> plans = new ArrayList<>();
        BigDecimal available = gross;

        for (PayrollSalaryAdvance adv : advanceRepository
                .findByStaffMemberIdAndPayrollMonthLessThanEqualAndStatusInOrderByPayrollMonthAscIdAsc(
                        staffMemberId, month, List.of(PayrollAdvanceStatus.DISBURSED))) {
            BigDecimal apply = adv.getAmount().min(available).max(BigDecimal.ZERO);
            plans.add(new DeductionPlan(PlanKind.ADVANCE, adv.getId(), "ADVANCE_" + adv.getId(),
                    "Avance sur salaire", apply, adv.getAmount().subtract(apply)));
            available = available.subtract(apply);
        }
        for (PayrollStaffLoanInstallment inst : loanInstallmentRepository.findDueForMemberAndMonth(
                staffMemberId, month, PayrollInstallmentStatus.PENDING)) {
            BigDecimal apply = inst.getAmount().min(available).max(BigDecimal.ZERO);
            plans.add(new DeductionPlan(PlanKind.LOAN_INSTALLMENT, inst.getId(), "LOAN_INST_" + inst.getId(),
                    "Échéance prêt #" + inst.getInstallmentNumber(), apply, inst.getAmount().subtract(apply)));
            available = available.subtract(apply);
        }
        for (PayrollDeductionItem d : deductionRepository
                .findByStaffMemberIdAndPayrollMonthLessThanEqualAndStatusOrderByPayrollMonthAscPriorityOrderAscIdAsc(
                        staffMemberId, month, PayrollDeductionStatus.PENDING)) {
            BigDecimal apply = d.getAmount().min(available).max(BigDecimal.ZERO);
            plans.add(new DeductionPlan(PlanKind.DEDUCTION_ITEM, d.getId(), "DEDUCTION_" + d.getId(),
                    d.getLabel(), apply, d.getAmount().subtract(apply)));
            available = available.subtract(apply);
        }
        return plans;
    }

    private PayrollPayslip buildPayslip(PayrollRun run, StaffMember member, LocalDate periodStart, LocalDate periodEnd) {
        StaffContract contract = staffDirectoryService.getActiveContract(member.getId());
        BigDecimal proratedBase = computeProratedBaseSalary(contract, periodStart, periodEnd);

        BigDecimal variableTotal = payableVariable(member.getId(), periodEnd);
        BigDecimal balance = proratedBase.add(variableTotal).setScale(2, RoundingMode.HALF_UP);
        BigDecimal gross = balance.max(BigDecimal.ZERO);

        PayrollPayslip slip = new PayrollPayslip();
        slip.setPayrollRunId(run.getId());
        slip.setStaffMemberId(member.getId());
        slip.setStaffContractId(contract != null ? contract.getId() : null);
        slip.setAgencyId(member.getAgencyId());
        slip.setPayrollMonth(run.getPayrollMonth());
        slip.setMatricule(member.getMatricule());
        slip.setStaffFullName(member.getFullName());
        slip.setJobRoleCode(contract != null ? contract.getJobRoleCode() : member.getJobRoleCode());
        slip.setAuthenticityCode(generateAuthenticityCode(run.getPayrollMonth()));
        slip.setBaseSalaryProrated(proratedBase);
        slip.setVariableEarnings(variableTotal);
        slip.setBonuses(BigDecimal.ZERO);
        slip.setGrossTotal(gross);
        slip.setGeneratedAt(LocalDateTime.now(clock));

        int order = 10;
        if (proratedBase.signum() > 0) {
            slip.addLine(line(PayrollPayslipLineType.EARNING, "BASE_SALARY", "Salaire de base proratisé", proratedBase, order += 10));
        }
        if (variableTotal.signum() > 0) {
            slip.addLine(line(PayrollPayslipLineType.EARNING, "COMMISSIONS", "Commissions et gains variables", variableTotal, order += 10));
        } else if (variableTotal.signum() < 0) {
            slip.addLine(line(PayrollPayslipLineType.EARNING, "COMMISSION_REVERSAL", "Reprise de commissions", variableTotal, order += 10));
        }
        if (balance.signum() < 0) {
            slip.addLine(line(PayrollPayslipLineType.INFO, "REVERSAL_CARRIED", "Reprise reportée au mois suivant", balance.negate(), order += 10));
        }

        BigDecimal appliedTotal = BigDecimal.ZERO;
        BigDecimal carriedOverTotal = BigDecimal.ZERO;
        for (DeductionPlan plan : planDeductions(member.getId(), run.getPayrollMonth(), gross)) {
            if (plan.apply().signum() > 0) {
                slip.addLine(line(PayrollPayslipLineType.DEDUCTION, plan.code(), plan.label(), plan.apply(), order += 10));
                appliedTotal = appliedTotal.add(plan.apply());
            }
            carriedOverTotal = carriedOverTotal.add(plan.carry());
        }

        slip.setDeductionsTotal(appliedTotal.setScale(2, RoundingMode.HALF_UP));
        slip.setCarriedOverDeductions(carriedOverTotal.setScale(2, RoundingMode.HALF_UP));
        slip.setNetPayable(gross.subtract(appliedTotal).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP));
        slip.setPaymentStatus(PayrollPaymentStatus.UNPAID);
        return slip;
    }

    /**
     * Gains acquis et pas encore payés jusqu'à la fin de la période : lignes du mois, commissions des mois
     * précédents versées depuis, corrections de journées figées et ajustements pas encore appliqués.
     */
    private BigDecimal payableVariable(Long staffMemberId, LocalDate periodEnd) {
        BigDecimal lines = dailyEarningRepository
                .findByStaffMemberIdAndBusinessDateLessThanEqualOrderByBusinessDateAsc(staffMemberId, periodEnd)
                .stream()
                .flatMap(e -> e.getLines().stream())
                .map(PayrollDailyEarningLine::getPayableAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal adjustments = adjustmentRepository
                .findByStaffMemberIdAndAppliedInRunIdIsNullAndTargetDateLessThanEqual(staffMemberId, periodEnd)
                .stream()
                .map(PayrollEarningAdjustment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return lines.add(adjustments).setScale(2, RoundingMode.HALF_UP);
    }

    private void freezeEarningsAndApplyDeductions(PayrollRun run, PayrollPayslip slip, LocalDateTime now) {
        for (PayrollDailyEarning e : dailyEarningRepository
                .findByStaffMemberIdAndBusinessDateLessThanEqualOrderByBusinessDateAsc(
                        slip.getStaffMemberId(), run.getPeriodEnd())) {
            boolean inPeriod = !e.getBusinessDate().isBefore(run.getPeriodStart());
            boolean owed = e.getLines().stream().anyMatch(l -> l.getPayableAmount().signum() != 0);
            if (!inPeriod && !owed) {
                continue;
            }
            if (e.getStatus() == PayrollEarningStatus.PROVISIONAL) {
                e.setStatus(PayrollEarningStatus.FROZEN);
                e.setFrozenAt(now);
            }
            e.getLines().forEach(l -> l.setPaidAmount(l.getEarnedAmount().subtract(l.getPendingAmount())));
            if (inPeriod || e.getPayrollRunId() == null) {
                e.setPayrollRunId(run.getId());
            }
            dailyEarningRepository.save(e);
        }
        List<PayrollEarningAdjustment> adjustments = adjustmentRepository
                .findByStaffMemberIdAndAppliedInRunIdIsNullAndTargetDateLessThanEqual(
                        slip.getStaffMemberId(), run.getPeriodEnd());
        for (PayrollEarningAdjustment adj : adjustments) {
            adj.setAppliedInRunId(run.getId());
            adjustmentRepository.save(adj);
        }

        String nextMonth = YearMonth.parse(run.getPayrollMonth()).plusMonths(1).toString();
        BigDecimal shortfall = slip.getBaseSalaryProrated().add(slip.getVariableEarnings()).negate();
        if (shortfall.signum() > 0) {
            createCarryItem(slip.getStaffMemberId(), slip.getAgencyId(), nextMonth,
                    PayrollDeductionType.OTHER, "Reprise de commissions " + run.getPayrollMonth(), shortfall, null);
        }
        for (DeductionPlan plan : planDeductions(slip.getStaffMemberId(), run.getPayrollMonth(), slip.getGrossTotal())) {
            if (plan.apply().signum() <= 0) {
                continue; // rien retenu : l'élément reste en attente et sera repris à la prochaine campagne
            }
            switch (plan.kind()) {
                case ADVANCE -> applyAdvance(run, plan, nextMonth);
                case LOAN_INSTALLMENT -> applyInstallment(run, plan, nextMonth);
                case DEDUCTION_ITEM -> applyDeductionItem(run, plan, nextMonth, now);
            }
        }
    }

    private void applyAdvance(PayrollRun run, DeductionPlan plan, String nextMonth) {
        PayrollSalaryAdvance adv = advanceRepository.findById(plan.sourceId()).orElseThrow();
        adv.setStatus(PayrollAdvanceStatus.DEDUCTED);
        adv.setDeductedInRunId(run.getId());
        advanceRepository.save(adv);
        if (plan.carry().signum() > 0) {
            createCarryItem(adv.getStaffMemberId(), adv.getAgencyId(), nextMonth,
                    PayrollDeductionType.SALARY_ADVANCE, "Reliquat avance #" + adv.getId(), plan.carry(), null);
        }
    }

    private void applyInstallment(PayrollRun run, DeductionPlan plan, String nextMonth) {
        PayrollStaffLoanInstallment inst = loanInstallmentRepository.findById(plan.sourceId()).orElseThrow();
        PayrollStaffLoan loan = inst.getLoan();
        inst.setStatus(PayrollInstallmentStatus.DEDUCTED);
        inst.setDeductedInRunId(run.getId());
        loanInstallmentRepository.save(inst);

        loan.setRemainingAmount(loan.getRemainingAmount().subtract(plan.apply()).max(BigDecimal.ZERO));
        if (plan.carry().signum() > 0) {
            // Le reliquat reste dû : il est reporté sur la prochaine échéance (ou une échéance créée).
            PayrollStaffLoanInstallment next = loan.getInstallments().stream()
                    .filter(i -> i.getStatus() == PayrollInstallmentStatus.PENDING
                            && i.getInstallmentNumber() > inst.getInstallmentNumber())
                    .findFirst()
                    .orElse(null);
            if (next != null) {
                next.setAmount(next.getAmount().add(plan.carry()));
            } else {
                PayrollStaffLoanInstallment extra = new PayrollStaffLoanInstallment();
                extra.setInstallmentNumber(inst.getInstallmentNumber() + 1);
                extra.setDueMonth(nextMonth);
                extra.setAmount(plan.carry());
                extra.setStatus(PayrollInstallmentStatus.PENDING);
                loan.addInstallment(extra);
            }
        }
        if (loan.getRemainingAmount().signum() == 0) {
            loan.setStatus(PayrollLoanStatus.REPAID);
        }
        loanRepository.save(loan);
    }

    private void applyDeductionItem(PayrollRun run, DeductionPlan plan, String nextMonth, LocalDateTime now) {
        PayrollDeductionItem item = deductionRepository.findById(plan.sourceId()).orElseThrow();
        item.setAppliedAmount(plan.apply());
        item.setCarriedOverAmount(plan.carry());
        item.setAppliedInRunId(run.getId());
        item.setStatus(plan.carry().signum() > 0 ? PayrollDeductionStatus.PARTIAL_CARRY_OVER : PayrollDeductionStatus.APPLIED);
        deductionRepository.save(item);
        if (plan.carry().signum() > 0) {
            createCarryItem(item.getStaffMemberId(), item.getAgencyId(), nextMonth, item.getDeductionType(),
                    "Report : " + item.getLabel(), plan.carry(), item.getDebtDocumentId());
        }
        if (item.getDebtDocumentId() != null) {
            debtService.settleFromPayroll(item.getDebtDocumentId(), plan.apply(),
                    "Retenue paie " + run.getReference(), now);
        }
    }

    private void createCarryItem(
            Long staffMemberId, Long agencyId, String month, PayrollDeductionType type,
            String label, BigDecimal amount, Long debtDocumentId) {
        PayrollDeductionItem carry = new PayrollDeductionItem();
        carry.setStaffMemberId(staffMemberId);
        carry.setAgencyId(agencyId);
        carry.setPayrollMonth(month);
        carry.setDeductionType(type);
        carry.setPriorityOrder(PayrollDeductionService.defaultPriority(type));
        carry.setLabel(label.length() > 200 ? label.substring(0, 200) : label);
        carry.setAmount(amount.setScale(2, RoundingMode.HALF_UP));
        carry.setDebtDocumentId(debtDocumentId);
        carry.setStatus(PayrollDeductionStatus.PENDING);
        carry.setState(State.ENABLED);
        deductionRepository.save(carry);
    }

    private PayrollRun lockRun(Long runId) {
        PayrollRun run = runRepository.lockById(runId)
                .orElseThrow(() -> new ResourceNotFoundException("Campagne de paie introuvable."));
        if (run.getAgencyId() != null) {
            staffDirectoryService.assertAgencyAccess(run.getAgencyId());
        }
        return run;
    }

    public BigDecimal computeProratedBaseSalary(StaffContract contract, LocalDate periodStart, LocalDate periodEnd) {
        if (contract == null || contract.getBaseSalary() == null || contract.getBaseSalary().signum() <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        LocalDate effectiveStart = contract.getStartDate().isAfter(periodStart) ? contract.getStartDate() : periodStart;
        LocalDate effectiveEnd = (contract.getEndDate() != null && contract.getEndDate().isBefore(periodEnd))
                ? contract.getEndDate()
                : periodEnd;
        if (effectiveEnd.isBefore(effectiveStart)) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        long totalDays = ChronoUnit.DAYS.between(periodStart, periodEnd) + 1;
        long activeDays = ChronoUnit.DAYS.between(effectiveStart, effectiveEnd) + 1;
        if (activeDays >= totalDays) {
            return contract.getBaseSalary().setScale(2, RoundingMode.HALF_UP);
        }
        return contract.getBaseSalary()
                .multiply(BigDecimal.valueOf(activeDays))
                .divide(BigDecimal.valueOf(totalDays), 2, RoundingMode.HALF_UP);
    }

    private PayrollPayslipLine line(PayrollPayslipLineType type, String code, String label, BigDecimal amount, int sortOrder) {
        PayrollPayslipLine l = new PayrollPayslipLine();
        l.setLineType(type);
        l.setCode(code);
        l.setLabel(label);
        l.setAmount(amount.setScale(2, RoundingMode.HALF_UP));
        l.setSortOrder(sortOrder);
        return l;
    }

    private String generateAuthenticityCode(String payrollMonth) {
        String token = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
        return "ELY-PAY-" + payrollMonth.replace("-", "") + "-" + token;
    }

    private String currentUsername() {
        User u = userService.getCurrentUser();
        if (u == null || !StringUtils.hasText(u.getUsername())) {
            throw new CustomValidationException("Utilisateur non identifié : opération de paie refusée.");
        }
        return u.getUsername();
    }

    public record MyRemunerationView(
            Long staffMemberId,
            String matricule,
            String fullName,
            String payrollMonth,
            BigDecimal baseSalary,
            BigDecimal variableEarningsMtd,
            BigDecimal pendingVariableMtd,
            List<MyDailyEarningView> dailyEarnings,
            List<MyAdvanceView> advances,
            List<MyLoanView> loans,
            List<MyPayslipView> payslips,
            List<MyScaleRuleView> scaleRules,
            LocalDate volumesDate,
            List<DailyEarningsVolumeService.ActivityVolume> dayVolumes
    ) {}

    public record MyScaleRuleView(
            String scaleCode,
            String activityType,
            String calcMode,
            BigDecimal ratePercent,
            BigDecimal flatAmount,
            BigDecimal minThreshold,
            BigDecimal maxCap,
            BigDecimal overrideRate,
            BigDecimal overrideFlat,
            boolean active) {}

    public record MyDailyEarningView(
            Long id, Long staffMemberId, LocalDate businessDate, BigDecimal grossVariable,
            BigDecimal adjustmentsTotal, BigDecimal netVariable, PayrollEarningStatus status,
            BigDecimal pendingAmount) {
        static MyDailyEarningView of(PayrollDailyEarning e) {
            return new MyDailyEarningView(e.getId(), e.getStaffMemberId(), e.getBusinessDate(), e.getGrossVariable(),
                    e.getAdjustmentsTotal(), e.getNetVariable(), e.getStatus(), e.getPendingAmount());
        }
    }

    public record MyAdvanceView(
            Long id, Long staffMemberId, String payrollMonth, BigDecimal amount, String reason,
            PayrollAdvanceStatus status, String requestedBy, LocalDateTime decidedAt, LocalDateTime disbursedAt) {
        public static MyAdvanceView of(PayrollSalaryAdvance a) {
            return new MyAdvanceView(a.getId(), a.getStaffMemberId(), a.getPayrollMonth(), a.getAmount(), a.getReason(),
                    a.getStatus(), a.getRequestedBy(), a.getDecidedAt(), a.getDisbursedAt());
        }
    }

    public record MyLoanInstallmentView(
            int installmentNumber, String dueMonth, BigDecimal amount, PayrollInstallmentStatus status) {}

    public record MyLoanView(
            Long id, BigDecimal principalAmount, BigDecimal remainingAmount, int installmentsCount,
            String firstRepaymentMonth, PayrollLoanStatus status, List<MyLoanInstallmentView> installments) {
        static MyLoanView of(PayrollStaffLoan l) {
            return new MyLoanView(l.getId(), l.getPrincipalAmount(), l.getRemainingAmount(),
                    l.getInstallmentsCount(), l.getFirstRepaymentMonth(), l.getStatus(),
                    l.getInstallments().stream()
                            .map(i -> new MyLoanInstallmentView(
                                    i.getInstallmentNumber(), i.getDueMonth(), i.getAmount(), i.getStatus()))
                            .toList());
        }
    }

    public record MyPayslipLineView(PayrollPayslipLineType lineType, String code, String label, BigDecimal amount) {}

    public record MyPayslipView(
            Long id, Long payrollRunId, Long staffMemberId, String matricule, String staffFullName,
            String jobRoleCode, String payrollMonth, String authenticityCode, BigDecimal baseSalaryProrated,
            BigDecimal variableEarnings, BigDecimal grossTotal, BigDecimal deductionsTotal,
            BigDecimal carriedOverDeductions, BigDecimal netPayable, BigDecimal paidAmount,
            PayrollPaymentStatus paymentStatus, List<MyPayslipLineView> lines) {
        static MyPayslipView of(PayrollPayslip p) {
            return new MyPayslipView(p.getId(), p.getPayrollRunId(), p.getStaffMemberId(), p.getMatricule(),
                    p.getStaffFullName(), p.getJobRoleCode(), p.getPayrollMonth(), p.getAuthenticityCode(),
                    p.getBaseSalaryProrated(), p.getVariableEarnings(), p.getGrossTotal(),
                    p.getDeductionsTotal(), p.getCarriedOverDeductions(), p.getNetPayable(),
                    p.getPaidAmount(), p.getPaymentStatus(),
                    p.getLines().stream()
                            .map(l -> new MyPayslipLineView(l.getLineType(), l.getCode(), l.getLabel(), l.getAmount()))
                            .toList());
        }
    }
}
