package com.optimize.elykia.payroll.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.organization.domain.StaffMember;
import com.optimize.elykia.payroll.domain.PayrollDeductionItem;
import com.optimize.elykia.payroll.domain.PayrollDeductionStatus;
import com.optimize.elykia.payroll.domain.PayrollDeductionType;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollDeductionItemRepository;
import com.optimize.elykia.sale.application.DebtService;
import com.optimize.elykia.sale.domain.DebtStatus;
import com.optimize.elykia.sale.domain.DebtType;
import com.optimize.elykia.sale.web.dto.DebtDocumentDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;

/**
 * Enregistre une retenue sur salaire. Le reste de la dette baisse à la validation
 * de la paie, par {@code DebtService.settleFromPayroll}, sans règlement en espèces.
 */
@Service
@RequiredArgsConstructor
public class DebtSalaryDeductionService {

    private final DebtService debtService;
    private final DailyEarningsVolumeService volumeService;
    private final PayrollDeductionService deductionService;
    private final PayrollDeductionItemRepository deductionRepository;
    private final Clock clock;

    @Transactional
    public PayrollDeductionItem schedule(Long debtId, BigDecimal amount, String payrollMonth) {
        DebtDocumentDto debt = debtService.getById(debtId);
        if (debt.getDebtType() == DebtType.CASH_SURPLUS) {
            throw new CustomValidationException("Un avoir ne se retient pas sur salaire.");
        }
        if (debt.getStatus() == DebtStatus.CANCELLED || debt.getStatus() == DebtStatus.SETTLED) {
            throw new CustomValidationException("La dette " + debt.getReference() + " n'est plus ouverte.");
        }
        if (debt.getRemainingAmount() == null || debt.getRemainingAmount() <= 0) {
            throw new CustomValidationException("Cette dette n'a plus de reste à retenir.");
        }
        if (deductionRepository.existsByDebtDocumentIdAndStatus(debtId, PayrollDeductionStatus.PENDING)) {
            throw new CustomValidationException(
                    "Une retenue sur salaire est déjà prévue pour la dette " + debt.getReference() + ".");
        }
        BigDecimal remaining = BigDecimal.valueOf(debt.getRemainingAmount()).setScale(2, RoundingMode.HALF_UP);
        BigDecimal requested = amount != null && amount.signum() > 0
                ? amount.setScale(2, RoundingMode.HALF_UP)
                : remaining;
        if (requested.compareTo(remaining) > 0) {
            throw new CustomValidationException("La retenue dépasse le reste de la dette.");
        }
        StaffMember staff = volumeService.resolveStaff(debt.getHolderUsername(), LocalDate.now(clock))
                .orElseThrow(() -> new CustomValidationException(
                        "Aucune fiche personnel pour " + debt.getHolderUsername()
                                + ". La retenue n'est pas enregistrée."));
        String month = payrollMonth != null && !payrollMonth.isBlank()
                ? payrollMonth.trim()
                : YearMonth.now(clock).toString();
        return deductionService.createDeduction(new PayrollDeductionService.DeductionCreateCommand(
                staff.getId(),
                month,
                PayrollDeductionType.COMMERCIAL_DEBT,
                null,
                "Retenue sur salaire — " + debt.getReference(),
                requested,
                debt.getId()));
    }
}
