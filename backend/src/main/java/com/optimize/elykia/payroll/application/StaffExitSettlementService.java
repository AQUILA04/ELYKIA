package com.optimize.elykia.payroll.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.finance.domain.TreasuryMovementNature;
import com.optimize.elykia.organization.application.StaffDirectoryService;
import com.optimize.elykia.organization.domain.StaffMember;
import com.optimize.elykia.organization.domain.StaffPaymentMode;
import com.optimize.elykia.payroll.domain.StaffExitSettlement;
import com.optimize.elykia.payroll.domain.StaffExitSettlementStatus;
import com.optimize.elykia.payroll.infrastructure.persistence.StaffExitSettlementRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StaffExitSettlementService {

    private final StaffExitSettlementRepository settlementRepository;
    private final StaffDirectoryService staffDirectoryService;
    private final UserService userService;
    private final PayrollTreasuryGateway treasuryGateway;
    private final Clock clock;

    public List<StaffExitSettlement> list(Long agencyId) {
        Long scopedAgency = staffDirectoryService.resolveAgencyScope(agencyId);
        if (scopedAgency != null) {
            return settlementRepository.findByAgencyIdOrderByIdDesc(scopedAgency);
        }
        return settlementRepository.findAllByOrderByIdDesc();
    }

    public StaffExitSettlement getById(Long id) {
        StaffExitSettlement s = settlementRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Solde de tout compte introuvable."));
        staffDirectoryService.assertAgencyAccess(s.getAgencyId());
        return s;
    }

    @Transactional
    public StaffExitSettlement createDraft(ExitSettlementCommand cmd) {
        if (cmd.staffMemberId() == null || !StringUtils.hasText(cmd.exitReason())) {
            throw new CustomValidationException("Le collaborateur et le motif de sortie sont obligatoires.");
        }
        StaffMember member = staffDirectoryService.getById(cmd.staffMemberId());

        StaffExitSettlement s = new StaffExitSettlement();
        s.setStaffMemberId(member.getId());
        s.setAgencyId(member.getAgencyId());
        s.setExitDate(cmd.exitDate() != null ? cmd.exitDate() : LocalDate.now(clock));
        s.setExitReason(cmd.exitReason().trim());
        s.setChkContractTerminated(cmd.chkContractTerminated());
        s.setChkAccountRevoked(cmd.chkAccountRevoked());
        s.setChkStockReturned(cmd.chkStockReturned());
        s.setChkCashGapsCleared(cmd.chkCashGapsCleared());
        s.setChkCreditBalanceRefunded(cmd.chkCreditBalanceRefunded());
        s.setChkLoansAndDebtsSettled(cmd.chkLoansAndDebtsSettled());
        s.setProratedSalary(nz(cmd.proratedSalary()));
        s.setUnpaidCommissions(nz(cmd.unpaidCommissions()));
        s.setCreditBalanceRefund(nz(cmd.creditBalanceRefund()));
        s.setExitIndemnity(nz(cmd.exitIndemnity()));
        s.setRemainingDeductions(nz(cmd.remainingDeductions()));
        s.setNetExitAmount(computeNet(s));
        s.setStatus(StaffExitSettlementStatus.DRAFT);
        s.setState(State.ENABLED);
        return settlementRepository.save(s);
    }

    @Transactional
    public StaffExitSettlement updateChecklist(Long id, ExitSettlementCommand cmd) {
        StaffExitSettlement s = getById(id);
        if (s.getStatus() != StaffExitSettlementStatus.DRAFT) {
            throw new CustomValidationException("Seul un solde de tout compte en brouillon peut être modifié.");
        }
        s.setChkContractTerminated(cmd.chkContractTerminated());
        s.setChkAccountRevoked(cmd.chkAccountRevoked());
        s.setChkStockReturned(cmd.chkStockReturned());
        s.setChkCashGapsCleared(cmd.chkCashGapsCleared());
        s.setChkCreditBalanceRefunded(cmd.chkCreditBalanceRefunded());
        s.setChkLoansAndDebtsSettled(cmd.chkLoansAndDebtsSettled());
        if (cmd.proratedSalary() != null) s.setProratedSalary(nz(cmd.proratedSalary()));
        if (cmd.unpaidCommissions() != null) s.setUnpaidCommissions(nz(cmd.unpaidCommissions()));
        if (cmd.creditBalanceRefund() != null) s.setCreditBalanceRefund(nz(cmd.creditBalanceRefund()));
        if (cmd.exitIndemnity() != null) s.setExitIndemnity(nz(cmd.exitIndemnity()));
        if (cmd.remainingDeductions() != null) s.setRemainingDeductions(nz(cmd.remainingDeductions()));
        s.setNetExitAmount(computeNet(s));
        return settlementRepository.save(s);
    }

    @Transactional
    public StaffExitSettlement validate(Long id) {
        StaffExitSettlement s = getById(id);
        if (s.getStatus() != StaffExitSettlementStatus.DRAFT) {
            throw new CustomValidationException("Seul un brouillon peut être validé.");
        }
        if (!s.isChecklistComplete()) {
            throw new CustomValidationException(
                    "Les 6 points de la checklist de sortie doivent être vérifiés avant validation.");
        }
        s.setStatus(StaffExitSettlementStatus.VALIDATED);
        s.setValidatedBy(currentUsername());
        s.setValidatedAt(LocalDateTime.now(clock));
        staffDirectoryService.markExited(s.getStaffMemberId(), s.getExitDate(), s.getExitReason());
        return settlementRepository.save(s);
    }

    @Transactional
    public StaffExitSettlement markPaid(Long id, StaffPaymentMode paymentMode) {
        StaffExitSettlement locked = settlementRepository.lockById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Solde de tout compte introuvable."));
        staffDirectoryService.assertAgencyAccess(locked.getAgencyId());
        StaffExitSettlement s = locked;
        if (s.getStatus() != StaffExitSettlementStatus.VALIDATED) {
            throw new CustomValidationException("Le solde de tout compte doit être validé avant paiement.");
        }
        String actor = currentUsername();
        if (s.getNetExitAmount() != null && s.getNetExitAmount().signum() > 0) {
            treasuryGateway.disburse(
                    s.getAgencyId(), paymentMode, s.getNetExitAmount(), TreasuryMovementNature.PAYROLL_SALARY_PAYMENT,
                    "PAYROLL_EXIT", "payroll-exit-" + s.getId(), "EXIT-" + s.getId(),
                    "Solde de tout compte #" + s.getId(), actor, LocalDate.now(clock));
        }
        s.setStatus(StaffExitSettlementStatus.PAID);
        s.setPaidBy(actor);
        s.setPaidAt(LocalDateTime.now(clock));
        return settlementRepository.save(s);
    }

    private BigDecimal computeNet(StaffExitSettlement s) {
        return s.getProratedSalary()
                .add(s.getUnpaidCommissions())
                .add(s.getCreditBalanceRefund())
                .add(s.getExitIndemnity())
                .subtract(s.getRemainingDeductions())
                .setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal nz(BigDecimal val) {
        return val != null ? val.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    private String currentUsername() {
        User u = userService.getCurrentUser();
        if (u == null || !StringUtils.hasText(u.getUsername())) {
            throw new CustomValidationException("Utilisateur non identifié : opération de paie refusée.");
        }
        return u.getUsername();
    }

    public record ExitSettlementCommand(
            Long staffMemberId,
            LocalDate exitDate,
            String exitReason,
            boolean chkContractTerminated,
            boolean chkAccountRevoked,
            boolean chkStockReturned,
            boolean chkCashGapsCleared,
            boolean chkCreditBalanceRefunded,
            boolean chkLoansAndDebtsSettled,
            BigDecimal proratedSalary,
            BigDecimal unpaidCommissions,
            BigDecimal creditBalanceRefund,
            BigDecimal exitIndemnity,
            BigDecimal remainingDeductions
    ) {}
}
