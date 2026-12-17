package com.optimize.elykia.finance.application;

import com.optimize.elykia.finance.infrastructure.persistence.FiscalDocumentNumbers;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.finance.domain.CashRegisterPayment;
import com.optimize.elykia.finance.domain.CashRegisterPaymentMode;
import com.optimize.elykia.finance.domain.CashSalesRegisterSession;
import com.optimize.elykia.finance.domain.FinanceDepositStatus;
import com.optimize.elykia.finance.domain.FinanceManagerRemittance;
import com.optimize.elykia.finance.domain.FinancePaymentMode;
import com.optimize.elykia.finance.domain.FinanceSessionRemittance;
import com.optimize.elykia.finance.domain.RemittanceStatus;
import com.optimize.elykia.finance.domain.TreasuryAccountKind;
import com.optimize.elykia.finance.domain.TreasuryMovement;
import com.optimize.elykia.finance.domain.TreasuryMovementNature;
import com.optimize.elykia.finance.infrastructure.persistence.CashRegisterPaymentRepository;
import com.optimize.elykia.finance.infrastructure.persistence.ExpenseRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDepositPaymentRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceManagerRemittanceRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceSessionRemittanceRepository;
import com.optimize.elykia.finance.web.dto.DeclareRemittanceRequest;
import com.optimize.elykia.finance.web.dto.ManagerRemittanceView;
import com.optimize.elykia.finance.web.dto.ReceiveRemittanceRequest;
import com.optimize.elykia.finance.web.dto.ReceiveSessionRemittanceRequest;
import com.optimize.elykia.finance.web.dto.RemittanceExpenseView;
import com.optimize.elykia.finance.web.dto.RemittancePreviewView;
import com.optimize.elykia.finance.web.dto.SessionRemittanceView;
import com.optimize.elykia.finance.web.dto.SubmitRemittanceRequest;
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
import java.util.List;

@Service
@Transactional
public class FinanceRemittanceService implements DepositRemittanceGuard {

    private static final SortWhitelist SORT = SortWhitelist.of(
            "periodStart", "periodEnd", "calculatedAmount", "countedAmount", "submittedAt", "status");

    private final FinanceSessionRemittanceRepository sessions;
    private final FinanceManagerRemittanceRepository remittances;
    private final FinanceDepositPaymentRepository depositPayments;
    private final ExpenseRepository expenses;
    private final CashRegisterPaymentRepository registerPayments;
    private final TreasuryLedgerService treasury;
    private final FinanceDayService financeDays;
    private final UserService users;
    private final FiscalDocumentNumbers documentNumbers;

    public FinanceRemittanceService(
            FinanceSessionRemittanceRepository sessions,
            FinanceManagerRemittanceRepository remittances,
            FinanceDepositPaymentRepository depositPayments,
            ExpenseRepository expenses,
            CashRegisterPaymentRepository registerPayments,
            TreasuryLedgerService treasury,
            FinanceDayService financeDays,
            UserService users,
            FiscalDocumentNumbers documentNumbers) {
        this.sessions = sessions;
        this.remittances = remittances;
        this.depositPayments = depositPayments;
        this.expenses = expenses;
        this.registerPayments = registerPayments;
        this.treasury = treasury;
        this.financeDays = financeDays;
        this.users = users;
        this.documentNumbers = documentNumbers;
    }

    public FinanceSessionRemittance openFromClosedSession(CashSalesRegisterSession session) {
        if (session == null || session.getId() == null || session.getAgencyId() == null) {
            return null;
        }
        return sessions.findBySessionId(session.getId()).orElseGet(() -> {
            BigDecimal[] electronic = electronicTotals(session.getId());
            FinanceSessionRemittance remittance = new FinanceSessionRemittance();
            remittance.setAgencyId(session.getAgencyId());
            remittance.setSessionId(session.getId());
            remittance.setCashierUsername(session.getCashierUsername());
            remittance.setBusinessDate(session.getSessionDate() != null ? session.getSessionDate() : LocalDate.now());
            double cash = session.getCountedClosing() != null ? session.getCountedClosing() : session.getExpectedClosing();
            remittance.setExpectedCash(money(cash));
            remittance.setExpectedFlooz(electronic[0]);
            remittance.setExpectedMixx(electronic[1]);
            remittance.setStatus(RemittanceStatus.PENDING);
            return sessions.save(remittance);
        });
    }

    @Transactional(readOnly = true)
    public List<SessionRemittanceView> pendingSessions() {
        return sessions.findByAgencyIdAndStatusOrderByBusinessDateAscIdAsc(requireAgency(), RemittanceStatus.PENDING)
                .stream().map(FinanceRemittanceService::toView).toList();
    }

    public SessionRemittanceView receiveSession(Long id, ReceiveSessionRemittanceRequest request) {
        FinanceSessionRemittance remittance = requireSession(id);
        if (remittance.getStatus() == RemittanceStatus.RECEIVED) {
            return toView(remittance);
        }
        BigDecimal cash = money(request == null ? null : request.recountedCash());
        BigDecimal flooz = money(request == null ? null : request.recountedFlooz());
        BigDecimal mixx = money(request == null ? null : request.recountedMixx());
        if (cash.signum() < 0 || flooz.signum() < 0 || mixx.signum() < 0) {
            throw new CustomValidationException("Un montant recompté ne peut pas être négatif.");
        }
        BigDecimal expected = remittance.getExpectedCash().add(remittance.getExpectedFlooz()).add(remittance.getExpectedMixx());
        BigDecimal recounted = cash.add(flooz).add(mixx);
        BigDecimal gap = recounted.subtract(expected).setScale(2, RoundingMode.HALF_UP);
        if (gap.signum() != 0 && (request == null || !StringUtils.hasText(request.note()))) {
            throw new CustomValidationException("Indiquez le motif de l'écart de la remise de caisse.");
        }
        LocalDate today = LocalDate.now();
        financeDays.ensureWritable(remittance.getAgencyId(), today);
        String actor = currentUsername();
        postSessionLeg(remittance, TreasuryAccountKind.GUICHET, cash, "CASH", actor, today);
        postSessionLeg(remittance, TreasuryAccountKind.FLOOZ, flooz, "FLOOZ", actor, today);
        postSessionLeg(remittance, TreasuryAccountKind.MIXX_BY_YAS, mixx, "MIXX", actor, today);
        remittance.setRecountedCash(cash);
        remittance.setRecountedFlooz(flooz);
        remittance.setRecountedMixx(mixx);
        remittance.setGapAmount(gap);
        remittance.setGapNote(request == null ? null : blankToNull(request.note(), 500));
        remittance.setStatus(RemittanceStatus.RECEIVED);
        remittance.setReceivedBy(actor);
        remittance.setReceivedAt(LocalDateTime.now());
        return toView(sessions.save(remittance));
    }

    @Transactional(readOnly = true)
    public RemittancePreviewView preview(LocalDate start, LocalDate end) {
        Period period = period(start, end);
        Long agencyId = requireAgency();
        List<RemittanceExpenseView> charges = expenses.findGuichetCharges(agencyId, period.start(), period.end()).stream()
                .map(expense -> new RemittanceExpenseView(
                        expense.getId(),
                        expense.getExpenseType() == null ? "" : expense.getExpenseType().getName(),
                        expense.getAmount(),
                        expense.getBeneficiary(),
                        StringUtils.hasText(expense.getReceiptObjectKey())))
                .toList();
        return new RemittancePreviewView(period.start(), period.end(), calculated(agencyId, period),
                guichetExpenses(agencyId, period), charges);
    }

    public ManagerRemittanceView submit(SubmitRemittanceRequest request) {
        if (request == null) {
            throw new CustomValidationException("Indiquez la période et le montant compté.");
        }
        Period period = period(request.periodStart(), request.periodEnd());
        BigDecimal counted = nonNegative(request.countedAmount(), "Indiquez le montant compté.");
        Long agencyId = requireAgency();
        assertPeriodFree(agencyId, period);
        BigDecimal due = calculated(agencyId, period);
        String note = requireGapNote(counted, due, request.note());
        LocalDate today = LocalDate.now();
        financeDays.ensureWritable(agencyId, today);
        FinanceManagerRemittance remittance = baseRemittance(agencyId, period, due, counted, note, currentUsername());
        remittance.setStatus(RemittanceStatus.PENDING);
        remittance.setDeclaredByManager(false);
        documentNumbers.next("RG", agencyId, today, 4).ifPresent(remittance::setDocumentNumber);
        return toView(remittances.save(remittance));
    }

    public ManagerRemittanceView receive(Long id, ReceiveRemittanceRequest request) {
        FinanceManagerRemittance remittance = requireManager(id);
        if (remittance.getStatus() == RemittanceStatus.RECEIVED) {
            return toView(remittance);
        }
        BigDecimal recounted = nonNegative(request == null ? null : request.recountedAmount(), "Indiquez le montant recompté.");
        String actor = currentUsername();
        if (actor.equals(remittance.getSubmittedBy())) {
            throw new CustomValidationException("La personne qui remet les fonds ne peut pas les réceptionner.");
        }
        String note = mergeNote(remittance.getGapNote(),
                requireGapNote(recounted, remittance.getCountedAmount(), request == null ? null : request.note()));
        LocalDate today = LocalDate.now();
        financeDays.ensureWritable(remittance.getAgencyId(), today);
        remittance.setRecountedAmount(recounted);
        remittance.setGapNote(note);
        remittance.setReceivedBy(actor);
        remittance.setReceivedAt(LocalDateTime.now());
        remittance.setStatus(RemittanceStatus.RECEIVED);
        remittance.setMovementId(moveToSafe(remittance, recounted, actor, today));
        expensesAttach(remittance);
        return toView(remittances.save(remittance));
    }

    public ManagerRemittanceView declareReceived(DeclareRemittanceRequest request) {
        if (request == null || !StringUtils.hasText(request.remitterUsername())) {
            throw new CustomValidationException("Indiquez la secrétaire qui a remis les fonds.");
        }
        Period period = period(request.periodStart(), request.periodEnd());
        BigDecimal counted = nonNegative(request.countedAmount(), "Indiquez le montant compté.");
        String actor = currentUsername();
        String remitter = request.remitterUsername().trim();
        if (actor.equals(remitter)) {
            throw new CustomValidationException("Indiquez la secrétaire qui a remis les fonds.");
        }
        Long agencyId = requireAgency();
        assertPeriodFree(agencyId, period);
        BigDecimal due = calculated(agencyId, period);
        String note = requireGapNote(counted, due, request.note());
        LocalDate today = LocalDate.now();
        financeDays.ensureWritable(agencyId, today);
        FinanceManagerRemittance remittance = baseRemittance(agencyId, period, due, counted, note, remitter);
        remittance.setDeclaredByManager(true);
        documentNumbers.next("RG", agencyId, today, 4).ifPresent(remittance::setDocumentNumber);
        remittance.setStatus(RemittanceStatus.RECEIVED);
        remittance.setRecountedAmount(counted);
        remittance.setReceivedBy(actor);
        remittance.setReceivedAt(LocalDateTime.now());
        remittances.saveAndFlush(remittance);
        remittance.setMovementId(moveToSafe(remittance, counted, actor, today));
        expensesAttach(remittance);
        return toView(remittances.save(remittance));
    }

    @Transactional(readOnly = true)
    public PageResponse<ManagerRemittanceView> list(Pageable pageable) {
        Pageable sorted = SORT.apply(withDefaultSort(pageable));
        return PageResponse.of(remittances.findByAgencyId(requireAgency(), sorted).map(FinanceRemittanceService::toView));
    }

    @Override
    public void assertDepositCancellable(Long agencyId, LocalDate businessDate) {
        if (agencyId == null || businessDate == null) {
            return;
        }
        if (remittances.existsByAgencyIdAndStatusAndPeriodStartLessThanEqualAndPeriodEndGreaterThanEqual(
                agencyId, RemittanceStatus.RECEIVED, businessDate, businessDate)) {
            throw new CustomValidationException("Ce versement est compris dans une remise déjà reçue.");
        }
    }

    BigDecimal calculated(Long agencyId, Period period) {
        BigDecimal deposits = money(depositPayments.sumByAgencyAndStatusAndModeBetween(
                agencyId, FinanceDepositStatus.RECEIVED, FinancePaymentMode.CASH, period.start(), period.end()));
        BigDecimal sessionsCash = money(sessions.sumRecountedCashBetween(
                agencyId, RemittanceStatus.RECEIVED, period.start(), period.end()));
        return deposits.add(sessionsCash).subtract(guichetExpenses(agencyId, period)).setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal guichetExpenses(Long agencyId, Period period) {
        return money(expenses.sumGuichetCharges(agencyId, period.start(), period.end()));
    }

    private void expensesAttach(FinanceManagerRemittance remittance) {
        for (com.optimize.elykia.finance.domain.Expense expense : expenses.findGuichetCharges(
                remittance.getAgencyId(), remittance.getPeriodStart(), remittance.getPeriodEnd())) {
            expense.setRemittanceId(remittance.getId());
        }
    }

    private void assertPeriodFree(Long agencyId, Period period) {
        if (remittances.existsByAgencyIdAndStatus(agencyId, RemittanceStatus.PENDING)) {
            throw new CustomValidationException("Une remise est déjà en attente pour cette agence.");
        }
        if (remittances.countOverlapping(agencyId, period.start(), period.end()) > 0) {
            throw new CustomValidationException("Cette période chevauche une remise déjà enregistrée.");
        }
    }

    private void postSessionLeg(
            FinanceSessionRemittance remittance, TreasuryAccountKind kind, BigDecimal amount,
            String leg, String actor, LocalDate today) {
        if (amount.signum() <= 0) {
            return;
        }
        Long accountId = treasury.accountId(remittance.getAgencyId(), kind);
        treasury.post(remittance.getAgencyId(), null, accountId, amount, TreasuryMovementNature.SESSION_REMITTANCE,
                "SESSION_REMITTANCE", "session-" + remittance.getId() + "-" + leg, today, null, null, actor);
    }

    private Long moveToSafe(FinanceManagerRemittance remittance, BigDecimal amount, String actor, LocalDate today) {
        if (amount.signum() <= 0) {
            return null;
        }
        Long guichet = treasury.accountId(remittance.getAgencyId(), TreasuryAccountKind.GUICHET);
        Long coffre = treasury.accountId(remittance.getAgencyId(), TreasuryAccountKind.COFFRE);
        TreasuryMovement movement = treasury.post(
                remittance.getAgencyId(), guichet, coffre, amount, TreasuryMovementNature.MANAGER_REMITTANCE,
                "MANAGER_REMITTANCE", "remittance-" + remittance.getId(), today, null, remittance.getGapNote(), actor);
        return movement == null ? null : movement.getId();
    }

    private FinanceSessionRemittance requireSession(Long id) {
        FinanceSessionRemittance remittance = sessions.findById(id)
                .orElseThrow(() -> new CustomValidationException("Cette remise de caisse est introuvable."));
        if (!requireAgency().equals(remittance.getAgencyId())) {
            throw new CustomValidationException("Cette remise de caisse est introuvable.");
        }
        return remittance;
    }

    private FinanceManagerRemittance requireManager(Long id) {
        FinanceManagerRemittance remittance = remittances.findById(id)
                .orElseThrow(() -> new CustomValidationException("Cette remise est introuvable."));
        if (!requireAgency().equals(remittance.getAgencyId())) {
            throw new CustomValidationException("Cette remise est introuvable.");
        }
        return remittance;
    }

    @SuppressWarnings("deprecation")
    private BigDecimal[] electronicTotals(Long sessionId) {
        BigDecimal flooz = BigDecimal.ZERO;
        BigDecimal mixx = BigDecimal.ZERO;
        for (CashRegisterPayment payment : registerPayments.findBySessionIdOrderByIdAsc(sessionId)) {
            BigDecimal amount = money(payment.getAmount() == null ? 0d : payment.getAmount());
            CashRegisterPaymentMode mode = payment.getMode();
            if (mode == CashRegisterPaymentMode.FLOOZ || mode == CashRegisterPaymentMode.MOBILE_MONEY) {
                flooz = flooz.add(amount);
            } else if (mode == CashRegisterPaymentMode.MIXX_BY_YAS) {
                mixx = mixx.add(amount);
            }
        }
        return new BigDecimal[] { flooz.setScale(2, RoundingMode.HALF_UP), mixx.setScale(2, RoundingMode.HALF_UP) };
    }

    private static FinanceManagerRemittance baseRemittance(
            Long agencyId, Period period, BigDecimal due, BigDecimal counted, String note, String submitter) {
        FinanceManagerRemittance remittance = new FinanceManagerRemittance();
        remittance.setAgencyId(agencyId);
        remittance.setPeriodStart(period.start());
        remittance.setPeriodEnd(period.end());
        remittance.setCalculatedAmount(due);
        remittance.setCountedAmount(counted);
        remittance.setGapNote(note);
        remittance.setSubmittedBy(submitter);
        remittance.setSubmittedAt(LocalDateTime.now());
        return remittance;
    }

    private static String requireGapNote(BigDecimal left, BigDecimal right, String note) {
        if (left.compareTo(right) != 0 && !StringUtils.hasText(note)) {
            throw new CustomValidationException("Indiquez le motif de l'écart de remise.");
        }
        return blankToNull(note, 500);
    }

    private static String mergeNote(String existing, String added) {
        if (!StringUtils.hasText(added)) {
            return existing;
        }
        if (!StringUtils.hasText(existing) || existing.equals(added)) {
            return added;
        }
        return truncate(existing + " " + added, 500);
    }

    private static Period period(LocalDate start, LocalDate end) {
        if (start == null || end == null) {
            throw new CustomValidationException("Indiquez le début et la fin de la période.");
        }
        if (end.isBefore(start)) {
            throw new CustomValidationException("La fin de période est antérieure au début.");
        }
        return new Period(start, end);
    }

    private static BigDecimal nonNegative(BigDecimal value, String message) {
        if (value == null || value.signum() < 0) {
            throw new CustomValidationException(message);
        }
        return money(value);
    }

    private static SessionRemittanceView toView(FinanceSessionRemittance remittance) {
        return new SessionRemittanceView(
                remittance.getId(), remittance.getSessionId(), remittance.getCashierUsername(),
                remittance.getBusinessDate(), remittance.getExpectedCash(), remittance.getExpectedFlooz(),
                remittance.getExpectedMixx(), remittance.getRecountedCash(), remittance.getRecountedFlooz(),
                remittance.getRecountedMixx(), remittance.getGapAmount(), remittance.getGapNote(),
                remittance.getStatus().name(), remittance.getReceivedBy());
    }

    private static ManagerRemittanceView toView(FinanceManagerRemittance remittance) {
        return new ManagerRemittanceView(
                remittance.getId(), remittance.getPeriodStart(), remittance.getPeriodEnd(),
                remittance.getCalculatedAmount(), remittance.getCountedAmount(), remittance.getRecountedAmount(),
                remittance.getGapNote(), remittance.getStatus().name(), remittance.isDeclaredByManager(),
                remittance.getSubmittedBy(), remittance.getReceivedBy(), remittance.getDocumentNumber());
    }

    private static Pageable withDefaultSort(Pageable pageable) {
        int page = pageable == null ? 0 : Math.max(0, pageable.getPageNumber());
        int size = pageable == null || pageable.getPageSize() <= 0 ? SortWhitelist.DEFAULT_PAGE_SIZE : pageable.getPageSize();
        Sort sort = pageable == null || pageable.getSort().isUnsorted()
                ? Sort.by(Sort.Direction.DESC, "submittedAt")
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

    private static BigDecimal money(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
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

    record Period(LocalDate start, LocalDate end) {
    }
}
