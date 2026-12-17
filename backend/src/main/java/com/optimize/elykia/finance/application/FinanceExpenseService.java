package com.optimize.elykia.finance.application;

import com.optimize.elykia.finance.infrastructure.persistence.FiscalDocumentNumbers;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.common.securities.service.ParameterService;
import com.optimize.elykia.finance.domain.Expense;
import com.optimize.elykia.finance.domain.ExpensePaymentStatus;
import com.optimize.elykia.finance.domain.ExpenseType;
import com.optimize.elykia.finance.domain.TreasuryAccountKind;
import com.optimize.elykia.finance.domain.TreasuryMovement;
import com.optimize.elykia.finance.domain.TreasuryMovementNature;
import com.optimize.elykia.finance.infrastructure.persistence.ExpenseRepository;
import com.optimize.elykia.finance.infrastructure.persistence.ExpenseTypeRepository;
import com.optimize.elykia.finance.web.dto.ExpenseTypeSettingsRequest;
import com.optimize.elykia.finance.web.dto.ExpenseTypeView;
import com.optimize.elykia.finance.web.dto.PaidExpenseView;
import com.optimize.elykia.finance.web.dto.PayExpenseRequest;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import com.optimize.elykia.shared.web.PageResponse;
import com.optimize.elykia.shared.web.SortWhitelist;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
@Transactional
public class FinanceExpenseService {

    private static final SortWhitelist SORT = SortWhitelist.of("expenseDate", "amount", "status");

    private final ExpenseRepository expenses;
    private final ExpenseTypeRepository types;
    private final TreasuryLedgerService treasury;
    private final FinanceDayService financeDays;
    private final ParameterService parameters;
    private final UserService users;
    private final FinanceDocumentStorage documents;
    private final FiscalDocumentNumbers documentNumbers;

    public FinanceExpenseService(
            ExpenseRepository expenses,
            ExpenseTypeRepository types,
            TreasuryLedgerService treasury,
            FinanceDayService financeDays,
            ParameterService parameters,
            UserService users,
            FinanceDocumentStorage documents,
            FiscalDocumentNumbers documentNumbers) {
        this.expenses = expenses;
        this.types = types;
        this.treasury = treasury;
        this.financeDays = financeDays;
        this.parameters = parameters;
        this.users = users;
        this.documents = documents;
        this.documentNumbers = documentNumbers;
    }

    @Transactional(readOnly = true)
    public List<ExpenseTypeView> types() {
        return types.findAll().stream().map(FinanceExpenseService::typeView).toList();
    }

    public ExpenseTypeView updateType(Long id, ExpenseTypeSettingsRequest request) {
        if (!FinanceAccess.has(users.getCurrentUser(), UserPermissionConstant.FINANCE_SETTINGS)) {
            throw new CustomValidationException("Seul le gestionnaire règle les types de dépense.");
        }
        if (request == null || !StringUtils.hasText(request.category())) {
            throw new CustomValidationException("Indiquez la catégorie.");
        }
        ExpenseType type = types.findById(id).orElseThrow(() -> new CustomValidationException("Ce type de dépense est introuvable."));
        type.setCategory(request.category().trim());
        type.setMonthlyBudget(request.monthlyBudget());
        type.setAttachmentRequiredAbove(request.attachmentRequiredAbove());
        type.setCountsAsAgencyCharge(request.countsAsAgencyCharge());
        return typeView(types.save(type));
    }

    public PaidExpenseView pay(PayExpenseRequest request, FinanceDocument receipt) {
        requirePayer();
        if (request == null || request.expenseTypeId() == null || request.amount() == null) {
            throw new CustomValidationException("Indiquez le type et le montant.");
        }
        BigDecimal amount = scale(request.amount());
        if (amount.signum() <= 0) {
            throw new CustomValidationException("Le montant est nul.");
        }
        if (!StringUtils.hasText(request.beneficiary()) || !StringUtils.hasText(request.description())) {
            throw new CustomValidationException("Indiquez le bénéficiaire et le motif.");
        }
        ExpenseType type = types.findById(request.expenseTypeId())
                .orElseThrow(() -> new CustomValidationException("Ce type de dépense est introuvable."));
        if (needsReceipt(type, amount) && !StringUtils.hasText(request.receiptReference())) {
            throw new CustomValidationException("Indiquez la référence du reçu.");
        }
        if (needsReceipt(type, amount) && (receipt == null || receipt.content() == null || receipt.content().length == 0)) {
            throw new CustomValidationException("Joignez la photo du reçu.");
        }
        if (receipt != null && receipt.content() != null && receipt.content().length > 0) {
            documents.requireSupported(receipt);
        }
        TreasuryAccountKind kind = accountKind(request.accountKind());
        assertAccountAllowed(kind);
        Long agencyId = requireAgency();
        LocalDate date = request.expenseDate() == null ? LocalDate.now() : request.expenseDate();
        financeDays.ensureWritable(agencyId, date);
        treasury.ensureDefaults(agencyId);
        Long accountId = treasury.accountId(agencyId, kind);
        if (kind != TreasuryAccountKind.GUICHET) {
            treasury.assertFunds(accountId, amount);
        }
        Expense expense = new Expense();
        expense.setAgencyId(agencyId);
        expense.setExpenseType(type);
        expense.setAmount(amount);
        expense.setExpenseDate(date);
        expense.setBeneficiary(request.beneficiary().trim());
        expense.setDescription(request.description().trim());
        expense.setStatus(ExpensePaymentStatus.PAID);
        expense.setPaidBy(currentUsername());
        expense.setPaidFromAccountId(accountId);
        expense.setPaidFromKind(kind.name());
        expense.setReceiptReference(blank(request.receiptReference()));
        documentNumbers.next("DEP", agencyId, date, 6).ifPresent(expense::setDocumentNumber);
        expenses.saveAndFlush(expense);
        TreasuryMovement movement = treasury.post(
                agencyId, accountId, null, amount, TreasuryMovementNature.EXPENSE_PAYMENT,
                "EXPENSE", "expense-" + expense.getId(), date, expense.getReceiptReference(),
                expense.getDescription(), currentUsername());
        if (movement != null) {
            expense.setMovementId(movement.getId());
        }
        if (receipt != null && receipt.content() != null && receipt.content().length > 0) {
            String key = "finance/expenses/" + agencyId + "/" + expense.getId() + "/receipt";
            documents.store(key, receipt);
            expense.setReceiptObjectKey(key);
            expense.setReceiptContentType(FinanceDocumentStorage.normalize(receipt.contentType()));
            expense.setReceiptFileName(fileName(receipt.fileName()));
        }
        expenses.save(expense);
        return toView(expense, budgetWarning(agencyId, type, date));
    }

    public PaidExpenseView cancel(Long id, String reason) {
        if (!StringUtils.hasText(reason)) {
            throw new CustomValidationException("Indiquez le motif de l'annulation.");
        }
        Expense expense = expenses.findById(id).orElseThrow(() -> new CustomValidationException("Cette dépense est introuvable."));
        if (!requireAgency().equals(expense.getAgencyId())) {
            throw new CustomValidationException("Cette dépense est introuvable.");
        }
        if (expense.getStatus() == ExpensePaymentStatus.CANCELLED) {
            return toView(expense, null);
        }
        if (expense.getRemittanceId() != null) {
            throw new CustomValidationException("Cette dépense est comprise dans une remise déjà reçue.");
        }
        Integer window = cancellationWindowDays(users.getCurrentUser());
        long elapsed = ChronoUnit.DAYS.between(expense.getExpenseDate(), LocalDate.now());
        if (window != null && elapsed > window) {
            throw new CustomValidationException("Le délai d'annulation de " + window + " jours est dépassé.");
        }
        financeDays.ensureWritable(expense.getAgencyId(), LocalDate.now());
        if (expense.getPaidFromAccountId() != null) {
            treasury.post(expense.getAgencyId(), null, expense.getPaidFromAccountId(), expense.getAmount(),
                    TreasuryMovementNature.EXPENSE_REVERSAL, "EXPENSE_CANCEL", "expense-" + expense.getId() + "-cancel",
                    LocalDate.now(), null, reason.trim(), currentUsername());
        }
        expense.setStatus(ExpensePaymentStatus.CANCELLED);
        expense.setCancelReason(reason.trim());
        return toView(expenses.save(expense), null);
    }

    @Transactional(readOnly = true)
    public FinanceDocument openReceipt(Long id) {
        Expense expense = expenses.findById(id).orElseThrow(() -> new CustomValidationException("Cette dépense est introuvable."));
        if (!requireAgency().equals(expense.getAgencyId()) || !StringUtils.hasText(expense.getReceiptObjectKey())) {
            throw new CustomValidationException("Le justificatif est introuvable.");
        }
        return new FinanceDocument(
                expense.getReceiptFileName(), expense.getReceiptContentType(), documents.read(expense.getReceiptObjectKey()));
    }

    @Transactional(readOnly = true)
    public PageResponse<PaidExpenseView> list(Pageable pageable) {
        return PageResponse.of(expenses.findByAgencyId(requireAgency(), SORT.apply(pageable)).map(expense -> toView(expense, null)));
    }

    private String budgetWarning(Long agencyId, ExpenseType type, LocalDate date) {
        if (type.getMonthlyBudget() == null || type.getMonthlyBudget().signum() <= 0) {
            return null;
        }
        LocalDate start = date.withDayOfMonth(1);
        LocalDate end = start.plusMonths(1).minusDays(1);
        BigDecimal spent = scale(expenses.sumPaidForType(agencyId, type.getId(), start, end));
        if (spent.compareTo(type.getMonthlyBudget()) > 0) {
            return "Le budget du mois est dépassé pour " + type.getName() + ".";
        }
        return null;
    }

    private void assertAccountAllowed(TreasuryAccountKind kind) {
        if (kind == TreasuryAccountKind.GUICHET) {
            return;
        }
        if (kind != TreasuryAccountKind.COFFRE && kind != TreasuryAccountKind.BANQUE) {
            throw new CustomValidationException("Cette caisse ne paie pas les dépenses.");
        }
        if (!FinanceAccess.has(users.getCurrentUser(), UserPermissionConstant.FINANCE_TREASURY_MOVE)) {
            throw new CustomValidationException("Le coffre et la banque se règlent par le gestionnaire.");
        }
    }

    private void requirePayer() {
        if (!FinanceAccess.has(users.getCurrentUser(), UserPermissionConstant.FINANCE_EXPENSE_PAY)) {
            throw new CustomValidationException("Vous n'êtes pas autorisé à enregistrer une dépense.");
        }
    }

    private Integer cancellationWindowDays(User user) {
        if (FinanceAccess.has(user, UserPermissionConstant.FINANCE_DEPOSIT_CANCEL_UNLIMITED)) {
            return null;
        }
        if (FinanceAccess.has(user, UserPermissionConstant.FINANCE_DEPOSIT_CANCEL_EXTENDED)) {
            return parameterDays("FINANCE_DEPOSIT_CANCEL_EXTENDED_DAYS", 7);
        }
        return parameterDays("FINANCE_DEPOSIT_CANCEL_DAYS", 3);
    }

    private int parameterDays(String key, int fallback) {
        String value = parameters.getValue(key);
        if (!StringUtils.hasText(value)) {
            return fallback;
        }
        try {
            int parsed = Integer.parseInt(value.trim());
            return parsed < 0 ? fallback : parsed;
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static boolean needsReceipt(ExpenseType type, BigDecimal amount) {
        return type.getAttachmentRequiredAbove() != null && amount.compareTo(type.getAttachmentRequiredAbove()) > 0;
    }

    private static TreasuryAccountKind accountKind(String raw) {
        if (!StringUtils.hasText(raw) || "GUICHET".equalsIgnoreCase(raw.trim())) {
            return TreasuryAccountKind.GUICHET;
        }
        try {
            return TreasuryAccountKind.valueOf(raw.trim());
        } catch (IllegalArgumentException ex) {
            throw new CustomValidationException("Cette caisse ne paie pas les dépenses.");
        }
    }

    private static PaidExpenseView toView(Expense expense, String warning) {
        return new PaidExpenseView(
                expense.getId(),
                expense.getExpenseType() == null ? "" : expense.getExpenseType().getName(),
                expense.getAmount(),
                expense.getExpenseDate(),
                expense.getBeneficiary(),
                expense.getDescription(),
                expense.getStatus() == null ? ExpensePaymentStatus.PAID.name() : expense.getStatus().name(),
                expense.getPaidFromKind(),
                expense.getReceiptReference(),
                expense.getRemittanceId(),
                StringUtils.hasText(expense.getReceiptObjectKey()),
                warning,
                expense.getDocumentNumber());
    }

    private static ExpenseTypeView typeView(ExpenseType type) {
        return new ExpenseTypeView(
                type.getId(), type.getName(), type.getCode(), type.getCategory(),
                type.getMonthlyBudget(), type.getAttachmentRequiredAbove(), type.isCountsAsAgencyCharge());
    }

    private static BigDecimal scale(BigDecimal value) {
        if (value == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private static String blank(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private static String fileName(String value) {
        String cleaned = value == null ? "recu" : value.replaceAll("[^A-Za-z0-9._-]", "_");
        if (!StringUtils.hasText(cleaned)) {
            return "recu";
        }
        return cleaned.length() > 255 ? cleaned.substring(0, 255) : cleaned;
    }

    private String currentUsername() {
        User user = users.getCurrentUser();
        if (user == null || !StringUtils.hasText(user.getUsername())) {
            return "system";
        }
        return user.getUsername();
    }

    private static Long requireAgency() {
        Long agencyId = AgencyContext.getCurrentAgencyId();
        if (agencyId == null) {
            throw new CustomValidationException("Aucune agence n'est sélectionnée.");
        }
        return agencyId;
    }
}
