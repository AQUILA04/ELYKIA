package com.optimize.elykia.payroll.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.finance.domain.Expense;
import com.optimize.elykia.finance.domain.ExpensePaymentStatus;
import com.optimize.elykia.finance.domain.ExpenseType;
import com.optimize.elykia.finance.infrastructure.persistence.ExpenseRepository;
import com.optimize.elykia.finance.infrastructure.persistence.ExpenseTypeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;

/**
 * Crée la dépense SALAIRE liée au paiement. L'écriture de trésorerie reste
 * celle déjà faite par {@link PayrollTreasuryGateway}.
 */
@Service
@RequiredArgsConstructor
public class PayrollSalaryExpenseService {

    private final ExpenseTypeRepository expenseTypeRepository;
    private final ExpenseRepository expenseRepository;
    private final UserService userService;
    private final Clock clock;

    @Transactional
    public Long record(Long agencyId, Long staffMemberId, String staffName, String payrollMonth,
                       BigDecimal amount, Long paymentId) {
        if (agencyId == null) {
            throw new CustomValidationException(
                    "Une agence est requise pour enregistrer la dépense de salaire.");
        }
        if (amount == null || amount.signum() <= 0 || paymentId == null) {
            throw new CustomValidationException("Le paiement de salaire est incomplet : dépense refusée.");
        }
        ExpenseType type = expenseTypeRepository.findByCodeIgnoreCase("SALAIRE")
                .orElseThrow(() -> new CustomValidationException(
                        "Le type de dépense SALAIRE est absent. Le paiement n'est pas enregistré."));
        Expense expense = new Expense();
        expense.setAgencyId(agencyId);
        expense.setExpenseType(type);
        expense.setAmount(amount);
        expense.setExpenseDate(LocalDate.now(clock));
        expense.setDescription("Salaire " + payrollMonth + " — " + staffName
                + " (collaborateur " + staffMemberId + ")");
        expense.setReference("PAYROLL-PAYMENT-" + paymentId);
        expense.setBeneficiary(staffName);
        expense.setStatus(ExpensePaymentStatus.PAID);
        expense.setPaidBy(currentUsername());
        expense.setState(State.ENABLED);
        Expense saved = expenseRepository.save(expense);
        if (saved.getId() == null) {
            throw new CustomValidationException("La dépense salaire n'a pas été enregistrée.");
        }
        return saved.getId();
    }

    private String currentUsername() {
        User user = userService.getCurrentUser();
        if (user != null && StringUtils.hasText(user.getUsername())) {
            return user.getUsername();
        }
        throw new CustomValidationException("Utilisateur non identifié : dépense de salaire refusée.");
    }
}
