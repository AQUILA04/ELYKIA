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
import com.optimize.elykia.payroll.domain.PayrollAdvanceStatus;
import com.optimize.elykia.payroll.domain.PayrollDeductionItem;
import com.optimize.elykia.payroll.domain.PayrollDeductionStatus;
import com.optimize.elykia.payroll.domain.PayrollDeductionType;
import com.optimize.elykia.payroll.domain.PayrollInstallmentStatus;
import com.optimize.elykia.payroll.domain.PayrollLoanStatus;
import com.optimize.elykia.payroll.domain.PayrollSalaryAdvance;
import com.optimize.elykia.payroll.domain.PayrollStaffLoan;
import com.optimize.elykia.payroll.domain.PayrollStaffLoanInstallment;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollDeductionItemRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollSalaryAdvanceRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollStaffLoanRepository;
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
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PayrollDeductionService {

    private static final BigDecimal DEFAULT_ADVANCE_CAP_RATIO = new BigDecimal("0.50");

    private final PayrollSalaryAdvanceRepository advanceRepository;
    private final PayrollStaffLoanRepository loanRepository;
    private final PayrollDeductionItemRepository deductionRepository;
    private final StaffDirectoryService staffDirectoryService;
    private final UserService userService;
    private final PayrollTreasuryGateway treasuryGateway;
    private final Clock clock;

    public List<PayrollSalaryAdvance> listAdvances(Long agencyId, String payrollMonth) {
        String month = resolveMonth(payrollMonth);
        Long scopedAgency = staffDirectoryService.resolveAgencyScope(agencyId);
        if (scopedAgency != null) {
            return advanceRepository.findByAgencyIdAndPayrollMonthOrderByIdDesc(scopedAgency, month);
        }
        return advanceRepository.findByPayrollMonthOrderByIdDesc(month);
    }

    @Transactional
    public PayrollSalaryAdvance requestAdvance(Long staffMemberId, String payrollMonth, BigDecimal amount, String reason) {
        StaffMember member = staffDirectoryService.getById(staffMemberId);
        assertNotSelf(member, "Vous ne pouvez pas saisir une avance à votre propre nom : utilisez l'espace self-service.");
        return createAdvanceInternal(member, payrollMonth, amount, reason);
    }

    @Transactional
    public PayrollSalaryAdvance requestMyAdvance(String payrollMonth, BigDecimal amount, String reason,
                                                 String clientRequestId) {
        StaffMember me = staffDirectoryService.getMyProfile();
        String key = clientRequestId == null || clientRequestId.isBlank() ? null : clientRequestId.trim();
        if (key != null) {
            // Renvoi après une réponse perdue : la demande existe déjà, le plafond n'est pas recompté.
            var existing = advanceRepository.findByStaffMemberIdAndClientRequestId(me.getId(), key);
            if (existing.isPresent()) {
                return existing.get();
            }
        }
        PayrollSalaryAdvance advance = createAdvanceInternal(me, payrollMonth, amount, reason);
        advance.setClientRequestId(key);
        return advance;
    }

    private PayrollSalaryAdvance createAdvanceInternal(StaffMember member, String payrollMonth, BigDecimal amount, String reason) {
        if (amount == null || amount.signum() <= 0) {
            throw new CustomValidationException("Le montant de l'avance doit être strictement positif.");
        }
        String month = resolveMonth(payrollMonth);
        StaffContract activeContract = staffDirectoryService.getActiveContract(member.getId());
        if (activeContract == null || activeContract.getBaseSalary() == null || activeContract.getBaseSalary().signum() <= 0) {
            // Sans salaire de base, le plafond de 50 % ne peut pas être calculé : on refuse plutôt que de l'ignorer.
            throw new CustomValidationException(
                    "Aucun contrat actif avec salaire de base : le plafond d'avance ne peut pas être vérifié.");
        }
        BigDecimal maxAllowed = activeContract.getBaseSalary()
                .multiply(DEFAULT_ADVANCE_CAP_RATIO)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal existingTotal = advanceRepository
                .findByStaffMemberIdAndPayrollMonthAndStatusIn(member.getId(), month,
                        List.of(PayrollAdvanceStatus.REQUESTED, PayrollAdvanceStatus.APPROVED, PayrollAdvanceStatus.DISBURSED))
                .stream()
                .map(PayrollSalaryAdvance::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (existingTotal.add(amount).compareTo(maxAllowed) > 0) {
            throw new CustomValidationException(
                    "Le cumul des avances (" + existingTotal.add(amount) + ") dépasse le plafond de 50 % du salaire de base (" + maxAllowed + ").");
        }

        PayrollSalaryAdvance adv = new PayrollSalaryAdvance();
        adv.setStaffMemberId(member.getId());
        adv.setAgencyId(member.getAgencyId());
        adv.setPayrollMonth(month);
        adv.setAmount(amount.setScale(2, RoundingMode.HALF_UP));
        adv.setReason(reason);
        adv.setStatus(PayrollAdvanceStatus.REQUESTED);
        adv.setRequestedBy(currentUsername());
        adv.setState(State.ENABLED);
        return advanceRepository.save(adv);
    }

    @Transactional
    public PayrollSalaryAdvance decideAdvance(Long advanceId, boolean approved) {
        PayrollSalaryAdvance adv = advanceRepository.lockById(advanceId)
                .orElseThrow(() -> new ResourceNotFoundException("Avance sur salaire introuvable."));
        staffDirectoryService.assertAgencyAccess(adv.getAgencyId());
        if (adv.getStatus() != PayrollAdvanceStatus.REQUESTED) {
            throw new CustomValidationException("Cette avance a déjà été statuée.");
        }
        assertNotSelf(staffDirectoryService.getById(adv.getStaffMemberId()),
                "Vous ne pouvez pas statuer sur votre propre avance.");
        adv.setStatus(approved ? PayrollAdvanceStatus.APPROVED : PayrollAdvanceStatus.REJECTED);
        adv.setDecidedBy(currentUsername());
        adv.setDecidedAt(LocalDateTime.now(clock));
        return advanceRepository.save(adv);
    }

    @Transactional
    public PayrollSalaryAdvance disburseAdvance(Long advanceId, StaffPaymentMode paymentMode) {
        PayrollSalaryAdvance adv = advanceRepository.lockById(advanceId)
                .orElseThrow(() -> new ResourceNotFoundException("Avance sur salaire introuvable."));
        staffDirectoryService.assertAgencyAccess(adv.getAgencyId());
        if (adv.getStatus() != PayrollAdvanceStatus.APPROVED) {
            throw new CustomValidationException("Seule une avance approuvée peut être décaissée.");
        }
        assertNotSelf(staffDirectoryService.getById(adv.getStaffMemberId()),
                "Vous ne pouvez pas décaisser votre propre avance.");
        // Sortie de trésorerie avec contrôle des fonds ; en cas d'échec le statut reste « approuvée ».
        treasuryGateway.disburse(
                adv.getAgencyId(), paymentMode, adv.getAmount(), TreasuryMovementNature.PAYROLL_ADVANCE,
                "PAYROLL_ADVANCE", "payroll-advance-" + adv.getId(), "ADV-" + adv.getId(),
                "Avance sur salaire " + adv.getPayrollMonth(), currentUsername(), LocalDate.now(clock));
        adv.setStatus(PayrollAdvanceStatus.DISBURSED);
        adv.setDisbursedAt(LocalDateTime.now(clock));
        return advanceRepository.save(adv);
    }

    public List<PayrollStaffLoan> listLoans(Long agencyId) {
        Long scopedAgency = staffDirectoryService.resolveAgencyScope(agencyId);
        if (scopedAgency != null) {
            return loanRepository.findByAgencyIdOrderByIdDesc(scopedAgency);
        }
        return loanRepository.findTop500ByOrderByIdDesc();
    }

    @Transactional
    public PayrollStaffLoan createLoan(LoanCreateCommand cmd) {
        if (cmd.staffMemberId() == null || cmd.principalAmount() == null || cmd.principalAmount().signum() <= 0
                || cmd.installmentsCount() <= 0) {
            throw new CustomValidationException("Collaborateur, montant positif et nombre d'échéances sont obligatoires.");
        }
        StaffMember member = staffDirectoryService.getById(cmd.staffMemberId());
        assertNotSelf(member, "Vous ne pouvez pas accorder un prêt à votre propre nom.");
        StaffContract contract = staffDirectoryService.getActiveContract(member.getId());
        if (contract == null || contract.getBaseSalary() == null || contract.getBaseSalary().signum() <= 0) {
            throw new CustomValidationException(
                    "Aucun contrat actif avec salaire de base : la capacité de remboursement ne peut pas être vérifiée.");
        }
        BigDecimal maxInstallment = contract.getBaseSalary().multiply(DEFAULT_ADVANCE_CAP_RATIO).setScale(2, RoundingMode.HALF_UP);
        BigDecimal installmentEstimate = cmd.principalAmount()
                .divide(BigDecimal.valueOf(cmd.installmentsCount()), 2, RoundingMode.UP);
        if (installmentEstimate.compareTo(maxInstallment) > 0) {
            throw new CustomValidationException("L'échéance mensuelle (" + installmentEstimate
                    + ") dépasse 50 % du salaire de base (" + maxInstallment + ") : allongez le nombre d'échéances.");
        }
        YearMonth startMonth = YearMonth.parse(resolveMonth(cmd.firstRepaymentMonth()));

        PayrollStaffLoan loan = new PayrollStaffLoan();
        loan.setStaffMemberId(member.getId());
        loan.setAgencyId(member.getAgencyId());
        loan.setPrincipalAmount(cmd.principalAmount().setScale(2, RoundingMode.HALF_UP));
        loan.setRemainingAmount(cmd.principalAmount().setScale(2, RoundingMode.HALF_UP));
        loan.setInstallmentsCount(cmd.installmentsCount());
        loan.setFirstRepaymentMonth(startMonth.toString());
        loan.setReason(cmd.reason());
        loan.setStatus(PayrollLoanStatus.ACTIVE);
        loan.setApprovedBy(currentUsername());
        loan.setApprovedAt(LocalDateTime.now(clock));
        loan.setState(State.ENABLED);

        BigDecimal baseInst = cmd.principalAmount()
                .divide(BigDecimal.valueOf(cmd.installmentsCount()), 2, RoundingMode.DOWN);
        BigDecimal allocated = BigDecimal.ZERO;
        for (int i = 1; i <= cmd.installmentsCount(); i++) {
            BigDecimal instAmount = (i == cmd.installmentsCount())
                    ? cmd.principalAmount().subtract(allocated).setScale(2, RoundingMode.HALF_UP)
                    : baseInst;
            allocated = allocated.add(instAmount);

            PayrollStaffLoanInstallment inst = new PayrollStaffLoanInstallment();
            inst.setInstallmentNumber(i);
            inst.setDueMonth(startMonth.plusMonths(i - 1L).toString());
            inst.setAmount(instAmount);
            inst.setStatus(PayrollInstallmentStatus.PENDING);
            loan.addInstallment(inst);
        }
        PayrollStaffLoan saved = loanRepository.save(loan);
        treasuryGateway.disburse(
                saved.getAgencyId(), cmd.paymentMode(), saved.getPrincipalAmount(), TreasuryMovementNature.PAYROLL_LOAN,
                "PAYROLL_LOAN", "payroll-loan-" + saved.getId(), "LOAN-" + saved.getId(),
                "Prêt personnel " + member.getFullName(), currentUsername(), LocalDate.now(clock));
        return saved;
    }

    public List<PayrollDeductionItem> listDeductions(Long agencyId, String payrollMonth) {
        String month = resolveMonth(payrollMonth);
        Long scopedAgency = staffDirectoryService.resolveAgencyScope(agencyId);
        if (scopedAgency != null) {
            return deductionRepository.findByAgencyIdAndPayrollMonthOrderByPriorityOrderAscIdAsc(scopedAgency, month);
        }
        return deductionRepository.findByPayrollMonthOrderByPriorityOrderAscIdAsc(month);
    }

    @Transactional
    public PayrollDeductionItem createDeduction(DeductionCreateCommand cmd) {
        if (cmd.staffMemberId() == null || cmd.amount() == null || cmd.amount().signum() <= 0
                || !StringUtils.hasText(cmd.label()) || cmd.deductionType() == null) {
            throw new CustomValidationException("Collaborateur, type, libellé et montant positif sont obligatoires.");
        }
        StaffMember member = staffDirectoryService.getById(cmd.staffMemberId());
        PayrollDeductionItem item = new PayrollDeductionItem();
        item.setStaffMemberId(member.getId());
        item.setAgencyId(member.getAgencyId());
        item.setPayrollMonth(resolveMonth(cmd.payrollMonth()));
        item.setDeductionType(cmd.deductionType());
        item.setPriorityOrder(cmd.priorityOrder() != null ? cmd.priorityOrder() : defaultPriority(cmd.deductionType()));
        item.setLabel(cmd.label().trim());
        item.setAmount(cmd.amount().setScale(2, RoundingMode.HALF_UP));
        item.setDebtDocumentId(cmd.debtDocumentId());
        item.setStatus(PayrollDeductionStatus.PENDING);
        item.setState(State.ENABLED);
        return deductionRepository.save(item);
    }

    static int defaultPriority(PayrollDeductionType type) {
        return switch (type) {
            case SALARY_ADVANCE -> 10;
            case STAFF_LOAN -> 20;
            case COMMERCIAL_DEBT -> 30;
            case CASH_GAP -> 40;
            case SANCTION -> 50;
            case OTHER -> 60;
        };
    }

    private String resolveMonth(String payrollMonth) {
        if (StringUtils.hasText(payrollMonth)) {
            return YearMonth.parse(payrollMonth.trim()).toString();
        }
        return YearMonth.now(clock).toString();
    }

    private String currentUsername() {
        User u = userService.getCurrentUser();
        if (u == null || !StringUtils.hasText(u.getUsername())) {
            throw new CustomValidationException("Utilisateur non identifié : opération de paie refusée.");
        }
        return u.getUsername();
    }

    /** Séparation des tâches : on ne traite pas sa propre rémunération. */
    private void assertNotSelf(StaffMember member, String message) {
        User me = userService.getCurrentUser();
        if (member != null && member.getUserId() != null && me != null && member.getUserId().equals(me.getId())) {
            throw new CustomValidationException(message);
        }
    }

    public record LoanCreateCommand(
            Long staffMemberId,
            BigDecimal principalAmount,
            int installmentsCount,
            String firstRepaymentMonth,
            String reason,
            StaffPaymentMode paymentMode
    ) {}

    public record DeductionCreateCommand(
            Long staffMemberId,
            String payrollMonth,
            PayrollDeductionType deductionType,
            Integer priorityOrder,
            String label,
            BigDecimal amount,
            Long debtDocumentId
    ) {}
}
