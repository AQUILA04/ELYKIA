package com.optimize.elykia.finance.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.common.securities.service.ParameterService;
import com.optimize.elykia.finance.domain.CashCount;
import com.optimize.elykia.finance.domain.CashCountLine;
import com.optimize.elykia.finance.domain.DenominationKind;
import com.optimize.elykia.finance.domain.DepositDenominations;
import com.optimize.elykia.finance.domain.FinanceDeposit;
import com.optimize.elykia.finance.domain.FinanceDepositPayment;
import com.optimize.elykia.finance.domain.FinancePaymentMode;
import com.optimize.elykia.finance.domain.TreasuryAccount;
import com.optimize.elykia.finance.domain.TreasuryAccountKind;
import com.optimize.elykia.finance.domain.TreasuryMovement;
import com.optimize.elykia.finance.domain.TreasuryMovementNature;
import com.optimize.elykia.finance.infrastructure.persistence.CashCountRepository;
import com.optimize.elykia.finance.infrastructure.persistence.TreasuryAccountRepository;
import com.optimize.elykia.finance.infrastructure.persistence.TreasuryMovementRepository;
import com.optimize.elykia.finance.web.dto.BillLineRequest;
import com.optimize.elykia.finance.web.dto.CashCountRequest;
import com.optimize.elykia.finance.web.dto.CashCountView;
import com.optimize.elykia.finance.web.dto.OpenBankAccountRequest;
import com.optimize.elykia.finance.web.dto.TreasuryAccountView;
import com.optimize.elykia.finance.web.dto.TreasuryMovementView;
import com.optimize.elykia.finance.web.dto.TreasuryTransferRequest;
import com.optimize.elykia.shared.web.PageResponse;
import com.optimize.elykia.shared.web.SortWhitelist;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@Transactional
public class TreasuryLedgerService implements TreasuryPosting {

    static final String GUICHET_LIMIT = "FINANCE_GUICHET_CASH_LIMIT";
    /** Sorties qui ne peuvent pas dépasser le solde du compte source. Un paiement de dépense déjà fait au guichet s'enregistre toujours. */
    private static final java.util.Set<TreasuryMovementNature> REQUIRES_FUNDS = java.util.EnumSet.of(
            TreasuryMovementNature.TRANSFER,
            TreasuryMovementNature.BANK_DEPOSIT,
            TreasuryMovementNature.BANK_WITHDRAWAL,
            TreasuryMovementNature.CREDIT_BALANCE_REFUND,
            TreasuryMovementNature.TONTINE_SURPLUS_REFUND,
            TreasuryMovementNature.PAYROLL_ADVANCE,
            TreasuryMovementNature.PAYROLL_LOAN,
            TreasuryMovementNature.PAYROLL_SALARY_PAYMENT);
    static final String ATTENTION = "Le guichet dépasse le plafond d'espèces : faites une remise au gestionnaire.";

    private static final SortWhitelist SORT = SortWhitelist.of("businessDate", "recordedAt", "amount", "nature");

    private final TreasuryAccountRepository accounts;
    private final TreasuryMovementRepository movements;
    private final CashCountRepository counts;
    private final FinanceDayService financeDays;
    private final ParameterService parameters;
    private final UserService users;
    private final FinanceDocumentStorage documents;

    public TreasuryLedgerService(
            TreasuryAccountRepository accounts,
            TreasuryMovementRepository movements,
            CashCountRepository counts,
            FinanceDayService financeDays,
            ParameterService parameters,
            UserService users,
            FinanceDocumentStorage documents) {
        this.accounts = accounts;
        this.movements = movements;
        this.counts = counts;
        this.financeDays = financeDays;
        this.parameters = parameters;
        this.users = users;
        this.documents = documents;
    }

    public List<TreasuryAccountView> listAccounts() {
        Long agencyId = requireAgency();
        ensureDefaults(agencyId);
        return accounts.findByAgencyIdAndActiveTrueOrderByIdAsc(agencyId).stream()
                .map(account -> toView(account, balance(account.getId())))
                .toList();
    }

    public List<TreasuryAccount> listAccountsRaw(Long agencyId) {
        return accounts.findByAgencyIdAndActiveTrueOrderByIdAsc(agencyId);
    }

    @Transactional(readOnly = true)
    public PageResponse<TreasuryMovementView> listMovements(Pageable pageable) {
        Long agencyId = requireAgency();
        Pageable sorted = SORT.apply(withDefaultSort(pageable));
        Map<Long, String> labels = new LinkedHashMap<>();
        for (TreasuryAccount account : accounts.findByAgencyIdAndActiveTrueOrderByIdAsc(agencyId)) {
            labels.put(account.getId(), account.getLabel());
        }
        return PageResponse.of(movements.findByAgencyId(agencyId, sorted)
                .map(movement -> toView(movement, labels)));
    }

    @Transactional(readOnly = true)
    public FinanceDocument openSlip(Long id) {
        TreasuryMovement movement = movements.findById(id)
                .orElseThrow(() -> new CustomValidationException("Le justificatif est introuvable."));
        if (!requireAgency().equals(movement.getAgencyId()) || !StringUtils.hasText(movement.getSlipObjectKey())) {
            throw new CustomValidationException("Le justificatif est introuvable.");
        }
        return new FinanceDocument(
                movement.getSlipFileName(), movement.getSlipContentType(), documents.read(movement.getSlipObjectKey()));
    }

    public TreasuryAccountView openBank(OpenBankAccountRequest request) {
        if (request == null || !StringUtils.hasText(request.label())) {
            throw new CustomValidationException("Indiquez le nom du compte banque.");
        }
        Long agencyId = requireAgency();
        ensureDefaults(agencyId);
        TreasuryAccount account = new TreasuryAccount();
        account.setAgencyId(agencyId);
        account.setKind(TreasuryAccountKind.BANQUE);
        account.setLabel(truncate(request.label().trim(), 120));
        account.setExternalReference(blankToNull(request.externalReference(), 120));
        account.setActive(true);
        accounts.save(account);
        return toView(account, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
    }

    public TreasuryMovementView transfer(TreasuryTransferRequest request) {
        return transfer(request, null);
    }

    public TreasuryMovementView transfer(TreasuryTransferRequest request, FinanceDocument slip) {
        if (request == null || request.fromAccountId() == null || request.toAccountId() == null) {
            throw new CustomValidationException("Indiquez le compte de départ et le compte d'arrivée.");
        }
        if (request.fromAccountId().equals(request.toAccountId())) {
            throw new CustomValidationException("Le compte de départ et le compte d'arrivée sont identiques.");
        }
        if (request.amount() == null || request.amount().signum() <= 0) {
            throw new CustomValidationException("Le montant du mouvement doit être supérieur à zéro.");
        }
        TreasuryMovementNature nature = parseTransferNature(request.nature());
        if (!StringUtils.hasText(request.reference())) {
            throw new CustomValidationException(nature == TreasuryMovementNature.BANK_DEPOSIT
                    ? "Indiquez le numéro du bordereau."
                    : "Indiquez la référence du mouvement.");
        }
        if (nature == TreasuryMovementNature.BANK_DEPOSIT) {
            if (slip == null || slip.content() == null || slip.content().length == 0) {
                throw new CustomValidationException("Joignez le scan du bordereau.");
            }
            documents.requireSupported(slip);
        }
        Long agencyId = requireAgency();
        ensureDefaults(agencyId);
        TreasuryAccount from = requireOwned(request.fromAccountId(), agencyId);
        TreasuryAccount to = requireOwned(request.toAccountId(), agencyId);
        assertTransferRoute(nature, from, to);
        LocalDate today = LocalDate.now();
        financeDays.ensureWritable(agencyId, today);
        TreasuryMovement movement = post(
                agencyId, from.getId(), to.getId(), request.amount(), nature,
                "TRANSFER", null, today, request.reference().trim(), request.note(), currentUsername());
        if (movement != null && nature == TreasuryMovementNature.BANK_DEPOSIT && slip != null) {
            String key = "finance/bank-deposits/" + agencyId + "/" + movement.getId() + "/slip";
            documents.store(key, slip);
            movement.setSlipObjectKey(key);
            movement.setSlipContentType(FinanceDocumentStorage.normalize(slip.contentType()));
            movement.setSlipFileName(slip.fileName());
            movements.save(movement);
        }
        return toView(movement, Map.of(from.getId(), from.getLabel(), to.getId(), to.getLabel()));
    }

    public CashCountView count(CashCountRequest request) {
        if (request == null || request.accountId() == null) {
            throw new CustomValidationException("Indiquez le compte à compter.");
        }
        Long agencyId = requireAgency();
        ensureDefaults(agencyId);
        TreasuryAccount account = requireOwned(request.accountId(), agencyId);
        LocalDate date = request.businessDate() != null ? request.businessDate() : LocalDate.now();
        financeDays.ensureWritable(agencyId, date);
        BigDecimal counted = countedAmount(account, request);
        BigDecimal calculated = balance(account.getId());
        BigDecimal gap = counted.subtract(calculated).setScale(2, RoundingMode.HALF_UP);
        if (gap.signum() != 0 && !StringUtils.hasText(request.note())) {
            throw new CustomValidationException("Indiquez le motif de l'écart de comptage.");
        }
        CashCount count = new CashCount();
        count.setAgencyId(agencyId);
        count.setAccountId(account.getId());
        count.setBusinessDate(date);
        count.setCalculatedAmount(calculated);
        count.setCountedAmount(counted);
        count.setGapAmount(gap);
        count.setNote(blankToNull(request.note(), 500));
        count.setCountedBy(currentUsername());
        count.setCountedAt(LocalDateTime.now());
        if (request.lines() != null && isCashAccount(account.getKind())) {
            for (BillLineRequest line : request.lines()) {
                CashCountLine stored = toLine(line);
                if (stored == null) {
                    continue;
                }
                stored.setCashCount(count);
                count.getLines().add(stored);
            }
        }
        counts.saveAndFlush(count);
        if (gap.signum() > 0) {
            post(agencyId, null, account.getId(), gap, TreasuryMovementNature.COUNT_ADJUSTMENT,
                    "CASH_COUNT", "count-" + count.getId(), date, null, request.note(), count.getCountedBy());
        } else if (gap.signum() < 0) {
            post(agencyId, account.getId(), null, gap.abs(), TreasuryMovementNature.COUNT_ADJUSTMENT,
                    "CASH_COUNT", "count-" + count.getId(), date, null, request.note(), count.getCountedBy());
        }
        return toView(count);
    }

    @Override
    public void postDeposit(FinanceDeposit deposit) {
        if (deposit == null || deposit.getId() == null) {
            return;
        }
        ensureDefaults(deposit.getAgencyId());
        Long firstMovement = null;
        for (FinanceDepositPayment payment : deposit.getPayments()) {
            if (payment.getAmount() == null || payment.getAmount().signum() <= 0) {
                continue;
            }
            Long to = accountId(deposit.getAgencyId(), kindOf(payment.getMode()));
            String sourceId = "deposit-" + deposit.getId() + "-payment-" + payment.getId();
            TreasuryMovement movement = post(
                    deposit.getAgencyId(), null, to, payment.getAmount(),
                    TreasuryMovementNature.COMMERCIAL_DEPOSIT, "DEPOSIT", sourceId,
                    deposit.getBusinessDate(), payment.getReference(), null, deposit.getReceivedBy());
            if (firstMovement == null && movement != null) {
                firstMovement = movement.getId();
            }
        }
        if (firstMovement != null) {
            deposit.setTreasuryMovementId(firstMovement);
        }
    }

    @Override
    public void reverseDeposit(FinanceDeposit deposit) {
        if (deposit == null || deposit.getId() == null) {
            return;
        }
        ensureDefaults(deposit.getAgencyId());
        for (FinanceDepositPayment payment : deposit.getPayments()) {
            if (payment.getAmount() == null || payment.getAmount().signum() <= 0) {
                continue;
            }
            Long from = accountId(deposit.getAgencyId(), kindOf(payment.getMode()));
            String sourceId = "deposit-" + deposit.getId() + "-payment-" + payment.getId() + "-cancel";
            post(deposit.getAgencyId(), from, null, payment.getAmount(),
                    TreasuryMovementNature.DEPOSIT_REVERSAL, "DEPOSIT_CANCEL", sourceId,
                    LocalDate.now(), payment.getReference(), "Annulation du versement", currentUsername());
        }
    }

    public TreasuryMovement post(
            Long agencyId, Long fromAccountId, Long toAccountId, BigDecimal rawAmount,
            TreasuryMovementNature nature, String sourceType, String sourceId, LocalDate businessDate,
            String reference, String note, String actor) {
        BigDecimal amount = money(rawAmount);
        if (amount.signum() <= 0) {
            return null;
        }
        if (StringUtils.hasText(sourceType) && StringUtils.hasText(sourceId)
                && movements.existsBySourceTypeAndSourceId(sourceType, sourceId)) {
            return null;
        }
        if (fromAccountId != null && REQUIRES_FUNDS.contains(nature)) {
            assertFunds(fromAccountId, amount);
        }
        TreasuryMovement movement = new TreasuryMovement();
        movement.setAgencyId(agencyId);
        movement.setBusinessDate(businessDate != null ? businessDate : LocalDate.now());
        movement.setFromAccountId(fromAccountId);
        movement.setToAccountId(toAccountId);
        movement.setAmount(amount);
        movement.setNature(nature);
        movement.setSourceType(sourceType);
        movement.setSourceId(sourceId);
        movement.setReference(blankToNull(reference, 120));
        movement.setNote(blankToNull(note, 500));
        movement.setRecordedBy(actor);
        movement.setRecordedAt(LocalDateTime.now());
        return movements.saveAndFlush(movement);
    }

    /** Refuse une sortie qui rendrait le compte négatif ; le compte est verrouillé pendant le contrôle. */
    public void assertFunds(Long accountId, BigDecimal rawAmount) {
        BigDecimal amount = money(rawAmount);
        TreasuryAccount account = accounts.lockById(accountId)
                .orElseThrow(() -> new CustomValidationException("Ce compte de trésorerie est introuvable."));
        BigDecimal available = balance(accountId);
        if (available.compareTo(amount) < 0) {
            throw new CustomValidationException("Le solde de « " + account.getLabel() + " » ("
                    + available.toPlainString() + ") ne couvre pas ce montant.");
        }
    }

    public BigDecimal balance(Long accountId) {
        BigDecimal incoming = money(movements.sumIncoming(accountId));
        BigDecimal outgoing = money(movements.sumOutgoing(accountId));
        return incoming.subtract(outgoing).setScale(2, RoundingMode.HALF_UP);
    }

    public Long accountId(Long agencyId, TreasuryAccountKind kind) {
        ensureDefaults(agencyId);
        return accounts.findByAgencyIdAndKind(agencyId, kind)
                .map(TreasuryAccount::getId)
                .orElseThrow(() -> new CustomValidationException("Le compte de trésorerie est introuvable."));
    }

    public void ensureDefaults(Long agencyId) {
        createIfMissing(agencyId, TreasuryAccountKind.GUICHET, "Guichet");
        createIfMissing(agencyId, TreasuryAccountKind.COFFRE, "Coffre");
        createIfMissing(agencyId, TreasuryAccountKind.FLOOZ, "Flooz");
        createIfMissing(agencyId, TreasuryAccountKind.MIXX_BY_YAS, "Mixx by Yas");
    }

    private void createIfMissing(Long agencyId, TreasuryAccountKind kind, String label) {
        if (accounts.findByAgencyIdAndKind(agencyId, kind).isPresent()) {
            return;
        }
        TreasuryAccount account = new TreasuryAccount();
        account.setAgencyId(agencyId);
        account.setKind(kind);
        account.setLabel(label);
        account.setActive(true);
        accounts.save(account);
    }

    private TreasuryAccount requireOwned(Long id, Long agencyId) {
        TreasuryAccount account = accounts.findById(id)
                .orElseThrow(() -> new CustomValidationException("Ce compte de trésorerie est introuvable."));
        if (!agencyId.equals(account.getAgencyId()) || !account.isActive()) {
            throw new CustomValidationException("Ce compte de trésorerie est introuvable.");
        }
        return account;
    }

    private static void assertTransferRoute(TreasuryMovementNature nature, TreasuryAccount from, TreasuryAccount to) {
        if (from.getKind() == TreasuryAccountKind.GUICHET && to.getKind() == TreasuryAccountKind.COFFRE) {
            throw new CustomValidationException("Le passage du guichet au coffre se fait par une remise.");
        }
        if (nature == TreasuryMovementNature.BANK_DEPOSIT
                && (from.getKind() != TreasuryAccountKind.COFFRE || to.getKind() != TreasuryAccountKind.BANQUE)) {
            throw new CustomValidationException("Un versement banque part du coffre vers un compte banque.");
        }
        if (nature == TreasuryMovementNature.BANK_WITHDRAWAL
                && (from.getKind() != TreasuryAccountKind.BANQUE || to.getKind() != TreasuryAccountKind.COFFRE)) {
            throw new CustomValidationException("Un retrait banque part d'un compte banque vers le coffre.");
        }
    }

    private static TreasuryMovementNature parseTransferNature(String raw) {
        if (!StringUtils.hasText(raw)) {
            throw new CustomValidationException("Indiquez la nature du mouvement.");
        }
        try {
            TreasuryMovementNature nature = TreasuryMovementNature.valueOf(raw.trim());
            if (nature == TreasuryMovementNature.BANK_DEPOSIT
                    || nature == TreasuryMovementNature.BANK_WITHDRAWAL
                    || nature == TreasuryMovementNature.TRANSFER) {
                return nature;
            }
        } catch (IllegalArgumentException ignored) {
            // message métier ci-dessous
        }
        throw new CustomValidationException("Cette nature de mouvement n'est pas autorisée.");
    }

    private BigDecimal countedAmount(TreasuryAccount account, CashCountRequest request) {
        if (isCashAccount(account.getKind())) {
            return sumLines(request.lines());
        }
        if (request.lines() != null && !request.lines().isEmpty()) {
            throw new CustomValidationException("Ce compte se rapproche par un montant, pas par un billetage.");
        }
        if (request.countedAmount() == null || request.countedAmount().signum() < 0) {
            throw new CustomValidationException("Indiquez le montant compté.");
        }
        return money(request.countedAmount());
    }

    private static boolean isCashAccount(TreasuryAccountKind kind) {
        return kind == TreasuryAccountKind.GUICHET || kind == TreasuryAccountKind.COFFRE;
    }

    private static BigDecimal sumLines(List<BillLineRequest> lines) {
        if (lines == null || lines.isEmpty()) {
            throw new CustomValidationException("Comptez les billets et les pièces.");
        }
        BigDecimal total = BigDecimal.ZERO;
        for (BillLineRequest line : lines) {
            CashCountLine stored = toLine(line);
            if (stored != null) {
                total = total.add(stored.getAmount());
            }
        }
        if (total.signum() < 0) {
            throw new CustomValidationException("Le comptage ne peut pas être négatif.");
        }
        return total.setScale(2, RoundingMode.HALF_UP);
    }

    private static CashCountLine toLine(BillLineRequest line) {
        if (line == null || line.faceValue() == null || line.quantity() == null || !StringUtils.hasText(line.kind())) {
            return null;
        }
        if (line.quantity() == 0) {
            return null;
        }
        if (line.quantity() < 0) {
            throw new CustomValidationException("Une quantité de billets ne peut pas être négative.");
        }
        DenominationKind kind;
        try {
            kind = DenominationKind.valueOf(line.kind().trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new CustomValidationException("Coupure inconnue.");
        }
        if (!DepositDenominations.allowed(line.faceValue(), kind)) {
            throw new CustomValidationException("Coupure inconnue.");
        }
        CashCountLine stored = new CashCountLine();
        stored.setFaceValue(line.faceValue());
        stored.setKind(kind);
        stored.setQuantity(line.quantity());
        stored.setAmount(BigDecimal.valueOf(line.faceValue())
                .multiply(BigDecimal.valueOf(line.quantity()))
                .setScale(2, RoundingMode.HALF_UP));
        return stored;
    }

    private TreasuryAccountView toView(TreasuryAccount account, BigDecimal accountBalance) {
        boolean attention = false;
        String message = null;
        if (account.getKind() == TreasuryAccountKind.GUICHET) {
            BigDecimal limit = guichetLimit();
            if (limit != null && accountBalance.compareTo(limit) > 0) {
                attention = true;
                message = ATTENTION;
            }
        }
        return new TreasuryAccountView(
                account.getId(), account.getKind().name(), account.getLabel(), account.getExternalReference(),
                accountBalance, attention, message);
    }

    private BigDecimal guichetLimit() {
        String value = parameters.getValue(GUICHET_LIMIT);
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            BigDecimal parsed = new BigDecimal(value.trim()).setScale(2, RoundingMode.HALF_UP);
            return parsed.signum() > 0 ? parsed : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static TreasuryMovementView toView(TreasuryMovement movement, Map<Long, String> labels) {
        return new TreasuryMovementView(
                movement.getId(),
                movement.getBusinessDate(),
                movement.getFromAccountId(),
                movement.getToAccountId(),
                labels.get(movement.getFromAccountId()),
                labels.get(movement.getToAccountId()),
                movement.getAmount(),
                movement.getNature().name(),
                movement.getReference(),
                movement.getNote(),
                movement.getRecordedBy(),
                movement.getRecordedAt(),
                StringUtils.hasText(movement.getSlipObjectKey()));
    }

    private static CashCountView toView(CashCount count) {
        return new CashCountView(
                count.getId(), count.getAccountId(), count.getBusinessDate(),
                count.getCalculatedAmount(), count.getCountedAmount(), count.getGapAmount(),
                count.getNote(), count.getCountedBy());
    }

    private static TreasuryAccountKind kindOf(FinancePaymentMode mode) {
        if (mode == FinancePaymentMode.FLOOZ) {
            return TreasuryAccountKind.FLOOZ;
        }
        if (mode == FinancePaymentMode.MIXX_BY_YAS) {
            return TreasuryAccountKind.MIXX_BY_YAS;
        }
        return TreasuryAccountKind.GUICHET;
    }

    private static Pageable withDefaultSort(Pageable pageable) {
        int page = pageable == null ? 0 : Math.max(0, pageable.getPageNumber());
        int size = pageable == null || pageable.getPageSize() <= 0 ? SortWhitelist.DEFAULT_PAGE_SIZE : pageable.getPageSize();
        Sort sort = pageable == null || pageable.getSort().isUnsorted()
                ? Sort.by(Sort.Direction.DESC, "recordedAt")
                : pageable.getSort();
        return PageRequest.of(page, size, sort);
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

    private static BigDecimal money(BigDecimal value) {
        if (value == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private static String blankToNull(String value, int max) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return truncate(value.trim(), max);
    }

    private static String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }
}
