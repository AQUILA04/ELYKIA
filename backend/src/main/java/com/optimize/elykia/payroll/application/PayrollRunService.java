package com.optimize.elykia.payroll.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.organization.application.StaffDirectoryService;
import com.optimize.elykia.organization.domain.StaffContract;
import com.optimize.elykia.organization.domain.StaffMember;
import com.optimize.elykia.organization.domain.StaffPaymentMode;
import com.optimize.elykia.organization.domain.StaffStatus;
import com.optimize.elykia.payroll.domain.PayrollAdvanceStatus;
import com.optimize.elykia.payroll.domain.PayrollDailyEarning;
import com.optimize.elykia.payroll.domain.PayrollDeductionItem;
import com.optimize.elykia.payroll.domain.PayrollDeductionStatus;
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
import java.util.List;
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
    private final Clock clock;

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

        BigDecimal totalGross = BigDecimal.ZERO;
        BigDecimal totalDeductions = BigDecimal.ZERO;
        BigDecimal totalNet = BigDecimal.ZERO;

        for (StaffMember member : staff) {
            PayrollPayslip slip = buildPayslip(run, member, periodStart, periodEnd);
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
     */
    @Transactional
    public PayrollRun validate(Long runId) {
        PayrollRun run = getRun(runId);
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
        for (PayrollPayslip slip : payslips) {
            freezeEarningsAndApplyDeductions(run, slip, now);
        }

        run.setStatus(PayrollRunStatus.VALIDATED);
        run.setValidatedBy(validator);
        run.setValidatedAt(now);
        return runRepository.save(run);
    }

    @Transactional
    public PayrollPayment payPayslip(
            Long payslipId,
            StaffPaymentMode paymentMode,
            BigDecimal amount,
            String externalReference,
            String notes) {
        PayrollPayslip slip = payslipRepository.findById(payslipId)
                .orElseThrow(() -> new ResourceNotFoundException("Bulletin de paie introuvable."));
        PayrollRun run = getRun(slip.getPayrollRunId());
        if (run.getStatus() != PayrollRunStatus.VALIDATED && run.getStatus() != PayrollRunStatus.PARTIALLY_PAID) {
            throw new CustomValidationException("La campagne doit être validée avant de décaisser un bulletin.");
        }
        BigDecimal remaining = slip.getNetPayable().subtract(slip.getPaidAmount());
        if (remaining.signum() <= 0) {
            throw new CustomValidationException("Ce bulletin est déjà intégralement payé.");
        }
        BigDecimal toPay = (amount != null && amount.signum() > 0) ? amount.setScale(2, RoundingMode.HALF_UP) : remaining;
        if (toPay.compareTo(remaining) > 0) {
            throw new CustomValidationException("Le montant saisi dépasse le net restant à payer (" + remaining + ").");
        }

        PayrollPayment payment = new PayrollPayment();
        payment.setPayslipId(slip.getId());
        payment.setPayrollRunId(run.getId());
        payment.setStaffMemberId(slip.getStaffMemberId());
        payment.setAgencyId(slip.getAgencyId());
        payment.setPaymentMode(paymentMode != null ? paymentMode : StaffPaymentMode.CASH);
        payment.setAmount(toPay);
        payment.setExternalReference(externalReference);
        payment.setPaidBy(currentUsername());
        payment.setPaidAt(LocalDateTime.now(clock));
        payment.setNotes(notes);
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

    /**
     * Espace self-service rémunération (RG-28 : strictement filtré sur le collaborateur connecté).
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
        List<PayrollPayslip> payslips = payslipRepository.findByStaffMemberIdOrderByPayrollMonthDesc(me.getId());

        return new MyRemunerationView(
                me.getId(),
                me.getMatricule(),
                me.getFullName(),
                ym.toString(),
                activeContract != null ? activeContract.getBaseSalary() : BigDecimal.ZERO,
                variableMtd,
                dailyEarnings,
                advances,
                loans,
                payslips
        );
    }

    private PayrollPayslip buildPayslip(PayrollRun run, StaffMember member, LocalDate periodStart, LocalDate periodEnd) {
        StaffContract contract = staffDirectoryService.getActiveContract(member.getId());
        BigDecimal proratedBase = computeProratedBaseSalary(contract, periodStart, periodEnd);

        List<PayrollDailyEarning> earnings = dailyEarningRepository
                .findByStaffMemberIdAndBusinessDateBetweenOrderByBusinessDateAsc(member.getId(), periodStart, periodEnd);
        BigDecimal variableTotal = earnings.stream()
                .map(PayrollDailyEarning::getNetVariable)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal gross = proratedBase.add(variableTotal).setScale(2, RoundingMode.HALF_UP);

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
        }

        // Retenues ordonnées avec plafonnement (net >= 0)
        BigDecimal available = gross;
        BigDecimal appliedTotal = BigDecimal.ZERO;
        BigDecimal carriedOverTotal = BigDecimal.ZERO;

        // 1. Avances décaissées du mois
        List<PayrollSalaryAdvance> advances = advanceRepository.findByStaffMemberIdAndPayrollMonthAndStatusIn(
                member.getId(), run.getPayrollMonth(), List.of(PayrollAdvanceStatus.DISBURSED));
        for (PayrollSalaryAdvance adv : advances) {
            BigDecimal apply = adv.getAmount().min(available);
            BigDecimal carry = adv.getAmount().subtract(apply);
            if (apply.signum() > 0) {
                slip.addLine(line(PayrollPayslipLineType.DEDUCTION, "ADVANCE_" + adv.getId(), "Avance sur salaire", apply, order += 10));
                available = available.subtract(apply);
                appliedTotal = appliedTotal.add(apply);
            }
            carriedOverTotal = carriedOverTotal.add(carry);
        }

        // 2. Échéances de prêts dues ce mois
        List<PayrollStaffLoanInstallment> installments = loanInstallmentRepository.findDueForMemberAndMonth(
                member.getId(), run.getPayrollMonth(), PayrollInstallmentStatus.PENDING);
        for (PayrollStaffLoanInstallment inst : installments) {
            BigDecimal apply = inst.getAmount().min(available);
            BigDecimal carry = inst.getAmount().subtract(apply);
            if (apply.signum() > 0) {
                slip.addLine(line(PayrollPayslipLineType.DEDUCTION, "LOAN_INST_" + inst.getId(),
                        "Échéance prêt #" + inst.getInstallmentNumber(), apply, order += 10));
                available = available.subtract(apply);
                appliedTotal = appliedTotal.add(apply);
            }
            carriedOverTotal = carriedOverTotal.add(carry);
        }

        // 3. Autres retenues (dettes commerciales, écarts, sanctions)
        List<PayrollDeductionItem> deductions = deductionRepository
                .findByStaffMemberIdAndPayrollMonthAndStatusOrderByPriorityOrderAscIdAsc(
                        member.getId(), run.getPayrollMonth(), PayrollDeductionStatus.PENDING);
        for (PayrollDeductionItem d : deductions) {
            BigDecimal apply = d.getAmount().min(available);
            BigDecimal carry = d.getAmount().subtract(apply);
            if (apply.signum() > 0) {
                slip.addLine(line(PayrollPayslipLineType.DEDUCTION, d.getDeductionType().name(), d.getLabel(), apply, order += 10));
                available = available.subtract(apply);
                appliedTotal = appliedTotal.add(apply);
            }
            carriedOverTotal = carriedOverTotal.add(carry);
        }

        slip.setDeductionsTotal(appliedTotal.setScale(2, RoundingMode.HALF_UP));
        slip.setCarriedOverDeductions(carriedOverTotal.setScale(2, RoundingMode.HALF_UP));
        slip.setNetPayable(gross.subtract(appliedTotal).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP));
        slip.setPaymentStatus(PayrollPaymentStatus.UNPAID);
        return slip;
    }

    private void freezeEarningsAndApplyDeductions(PayrollRun run, PayrollPayslip slip, LocalDateTime now) {
        List<PayrollDailyEarning> earnings = dailyEarningRepository
                .findByStaffMemberIdAndBusinessDateBetweenOrderByBusinessDateAsc(
                        slip.getStaffMemberId(), run.getPeriodStart(), run.getPeriodEnd());
        for (PayrollDailyEarning e : earnings) {
            if (e.getStatus() == PayrollEarningStatus.PROVISIONAL) {
                e.setStatus(PayrollEarningStatus.FROZEN);
                e.setFrozenAt(now);
                e.setPayrollRunId(run.getId());
                dailyEarningRepository.save(e);
            }
        }
        List<PayrollEarningAdjustment> adjustments = adjustmentRepository
                .findByStaffMemberIdAndAppliedInRunIdIsNullAndTargetDateBetween(
                        slip.getStaffMemberId(), run.getPeriodStart(), run.getPeriodEnd());
        for (PayrollEarningAdjustment adj : adjustments) {
            adj.setAppliedInRunId(run.getId());
            adjustmentRepository.save(adj);
        }

        BigDecimal available = slip.getGrossTotal();

        for (PayrollSalaryAdvance adv : advanceRepository.findByStaffMemberIdAndPayrollMonthAndStatusIn(
                slip.getStaffMemberId(), run.getPayrollMonth(), List.of(PayrollAdvanceStatus.DISBURSED))) {
            BigDecimal apply = adv.getAmount().min(available);
            if (apply.compareTo(adv.getAmount()) >= 0) {
                adv.setStatus(PayrollAdvanceStatus.DEDUCTED);
                adv.setDeductedInRunId(run.getId());
                advanceRepository.save(adv);
            }
            available = available.subtract(apply);
        }

        for (PayrollStaffLoanInstallment inst : loanInstallmentRepository.findDueForMemberAndMonth(
                slip.getStaffMemberId(), run.getPayrollMonth(), PayrollInstallmentStatus.PENDING)) {
            BigDecimal apply = inst.getAmount().min(available);
            if (apply.compareTo(inst.getAmount()) >= 0) {
                inst.setStatus(PayrollInstallmentStatus.DEDUCTED);
                inst.setDeductedInRunId(run.getId());
                PayrollStaffLoan loan = inst.getLoan();
                BigDecimal nextRemaining = loan.getRemainingAmount().subtract(apply).max(BigDecimal.ZERO);
                loan.setRemainingAmount(nextRemaining);
                if (nextRemaining.signum() == 0) {
                    loan.setStatus(PayrollLoanStatus.REPAID);
                }
                loanRepository.save(loan);
            }
            available = available.subtract(apply);
        }

        for (PayrollDeductionItem item : deductionRepository
                .findByStaffMemberIdAndPayrollMonthAndStatusOrderByPriorityOrderAscIdAsc(
                        slip.getStaffMemberId(), run.getPayrollMonth(), PayrollDeductionStatus.PENDING)) {
            BigDecimal apply = item.getAmount().min(available);
            BigDecimal carry = item.getAmount().subtract(apply);
            item.setAppliedAmount(apply);
            item.setCarriedOverAmount(carry);
            item.setAppliedInRunId(run.getId());
            item.setStatus(carry.signum() > 0 ? PayrollDeductionStatus.PARTIAL_CARRY_OVER : PayrollDeductionStatus.APPLIED);
            deductionRepository.save(item);
            if (apply.signum() > 0 && item.getDebtDocumentId() != null) {
                debtService.settleFromPayroll(item.getDebtDocumentId(), apply.doubleValue(),
                        "Retenue paie " + run.getReference(), now);
            }
            available = available.subtract(apply);
        }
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
        try {
            User u = userService.getCurrentUser();
            if (u != null && StringUtils.hasText(u.getUsername())) {
                return u.getUsername();
            }
        } catch (Exception ignored) {
            // fallback
        }
        return "System";
    }

    public record MyRemunerationView(
            Long staffMemberId,
            String matricule,
            String fullName,
            String payrollMonth,
            BigDecimal baseSalary,
            BigDecimal variableEarningsMtd,
            List<PayrollDailyEarning> dailyEarnings,
            List<PayrollSalaryAdvance> advances,
            List<PayrollStaffLoan> loans,
            List<PayrollPayslip> payslips
    ) {}
}
