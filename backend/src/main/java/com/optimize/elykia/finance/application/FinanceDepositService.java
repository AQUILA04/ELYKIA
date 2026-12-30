package com.optimize.elykia.finance.application;

import com.optimize.elykia.finance.infrastructure.persistence.FiscalDocumentNumbers;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.common.securities.service.ParameterService;
import com.optimize.elykia.finance.domain.CommercialCashCategory;
import com.optimize.elykia.finance.event.CashDepositChangedEvent;
import com.optimize.elykia.finance.domain.CommercialCashDay;
import com.optimize.elykia.finance.domain.CommercialCashDayState;
import com.optimize.elykia.finance.domain.DenominationKind;
import com.optimize.elykia.finance.domain.DepositDenominations;
import com.optimize.elykia.finance.domain.FinanceAuthenticityCodes;
import com.optimize.elykia.finance.domain.FinanceDay;
import com.optimize.elykia.finance.domain.FinanceDayRegularization;
import com.optimize.elykia.finance.domain.FinanceDayStatus;
import com.optimize.elykia.finance.domain.FinanceDeposit;
import com.optimize.elykia.finance.domain.FinanceDepositAllocation;
import com.optimize.elykia.finance.domain.FinanceDepositBill;
import com.optimize.elykia.finance.domain.FinanceDepositCancellation;
import com.optimize.elykia.finance.domain.FinanceDepositPayment;
import com.optimize.elykia.finance.domain.FinanceDepositStatus;
import com.optimize.elykia.finance.domain.FinancePaymentMode;
import com.optimize.elykia.finance.infrastructure.persistence.CommercialCashDayRepository;
import com.optimize.elykia.finance.infrastructure.persistence.CommercialCashEntryRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDayRegularizationRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDayRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDepositAllocationRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDepositCancellationRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDepositRepository;
import com.optimize.elykia.finance.web.dto.AllocationLineRequest;
import com.optimize.elykia.finance.web.dto.BillLineRequest;
import com.optimize.elykia.finance.web.dto.CancelDepositRequest;
import com.optimize.elykia.finance.web.dto.DepositAllocationView;
import com.optimize.elykia.finance.web.dto.DepositBillView;
import com.optimize.elykia.finance.web.dto.DepositDayRemainingView;
import com.optimize.elykia.finance.web.dto.DepositPaymentView;
import com.optimize.elykia.finance.web.dto.DepositPreviewView;
import com.optimize.elykia.finance.web.dto.DepositVerificationView;
import com.optimize.elykia.finance.web.dto.FinanceDepositDetailView;
import com.optimize.elykia.finance.web.dto.FinanceDepositView;
import com.optimize.elykia.finance.web.dto.MobilePaymentRequest;
import com.optimize.elykia.finance.web.dto.OpenCommercialView;
import com.optimize.elykia.finance.web.dto.ReceiveDepositRequest;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import com.optimize.elykia.shared.web.PageResponse;
import com.optimize.elykia.shared.web.SortWhitelist;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class FinanceDepositService {

    private static final SortWhitelist SORT = SortWhitelist.of(
            "receiptNumber", "commercialUsername", "amount", "businessDate", "status", "receivedAt");
    /** Une journée dont l'écart est reporté reste ventilable : le commercial peut la payer avant l'échéance. */
    private static final EnumSet<CommercialCashDayState> OPENABLE = EnumSet.of(
            CommercialCashDayState.OPEN, CommercialCashDayState.GAP_PENDING, CommercialCashDayState.DEFERRED);

    private final FinanceDepositRepository deposits;
    private final FinanceDepositAllocationRepository allocations;
    private final FinanceDepositCancellationRepository cancellations;
    private final CommercialCashDayRepository days;
    private final CommercialCashEntryRepository entries;
    private final FinanceDayRepository financeDays;
    private final FinanceDayRegularizationRepository regularizations;
    private final FinanceDayService financeDayService;
    private final ParameterService parameters;
    private final UserService users;
    private final TreasuryPosting treasury;
    private final DepositRemittanceGuard remittances;
    private final CreditBalanceService credits;
    private final FiscalDocumentNumbers documentNumbers;
    private final org.springframework.context.ApplicationEventPublisher events;

    public FinanceDepositService(
            FinanceDepositRepository deposits,
            FinanceDepositAllocationRepository allocations,
            FinanceDepositCancellationRepository cancellations,
            CommercialCashDayRepository days,
            CommercialCashEntryRepository entries,
            FinanceDayRepository financeDays,
            FinanceDayRegularizationRepository regularizations,
            FinanceDayService financeDayService,
            ParameterService parameters,
            UserService users,
            TreasuryPosting treasury,
            DepositRemittanceGuard remittances,
            CreditBalanceService credits,
            FiscalDocumentNumbers documentNumbers,
            org.springframework.context.ApplicationEventPublisher events) {
        this.deposits = deposits;
        this.allocations = allocations;
        this.cancellations = cancellations;
        this.days = days;
        this.entries = entries;
        this.financeDays = financeDays;
        this.regularizations = regularizations;
        this.financeDayService = financeDayService;
        this.parameters = parameters;
        this.users = users;
        this.treasury = treasury;
        this.remittances = remittances;
        this.credits = credits;
        this.documentNumbers = documentNumbers;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<OpenCommercialView> openCommercials() {
        Map<String, BigDecimal[]> totals = new LinkedHashMap<>();
        for (CommercialCashDay day : days.findByAgencyIdAndStateIn(requireAgency(), OPENABLE)) {
            BigDecimal[] row = totals.computeIfAbsent(day.getCommercialUsername(), key -> new BigDecimal[] {
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO
            });
            row[0] = row[0].add(CommercialCashDayBalances.scale(day.getAmountDue()));
            row[1] = row[1].add(CommercialCashDayBalances.scale(day.getAmountDeposited()));
            row[2] = row[2].add(CommercialCashDayBalances.scale(day.getGapAmount()));
        }
        return totals.entrySet().stream()
                .map(entry -> new OpenCommercialView(entry.getKey(), entry.getValue()[0], entry.getValue()[1], entry.getValue()[2]))
                .toList();
    }

    @Transactional(readOnly = true)
    public DepositPreviewView preview(ReceiveDepositRequest request) {
        String commercial = requireCommercial(request);
        Counted counted = count(request);
        List<DepositAllocator.Slice> slices = slices(requireAgency(), commercial);
        List<DepositAllocator.Line> requested = toLines(request == null ? null : request.allocations());
        DepositAllocator.Proposal proposal = DepositAllocator.accept(slices, requested, counted.total());
        return new DepositPreviewView(
                commercial,
                slices.stream().map(DepositAllocator.Slice::remaining).reduce(BigDecimal.ZERO, BigDecimal::add),
                counted.total(),
                proposal.surplus(),
                remainingDays(requireAgency(), commercial, slices),
                proposal.lines().stream().map(this::toAllocationView).toList());
    }

    @Transactional
    public FinanceDepositDetailView receive(ReceiveDepositRequest request) {
        String commercial = requireCommercial(request);
        if (request == null || !StringUtils.hasText(request.idempotencyKey())) {
            throw new CustomValidationException("La clé d'enregistrement est obligatoire.");
        }
        Counted counted = count(request);
        if (counted.total().signum() <= 0) {
            throw new CustomValidationException("Le montant compté est nul.");
        }
        Long agencyId = requireAgency();
        // Verrou sur les journées du commercial avant de lire les tranches et la clé d'enregistrement.
        days.lockOpenDays(agencyId, commercial, OPENABLE);
        String key = request.idempotencyKey().trim();
        FinanceDeposit existing = deposits.findByIdempotencyKey(key).orElse(null);
        if (existing != null) {
            if (!agencyId.equals(existing.getAgencyId())) {
                throw new CustomValidationException("Ce versement est déjà enregistré.");
            }
            return detailOf(existing);
        }
        LocalDate today = LocalDate.now();
        financeDayService.ensureWritable(agencyId, today);
        DepositAllocator.Proposal proposal = DepositAllocator.accept(
                slices(agencyId, commercial), toLines(request.allocations()), counted.total());

        FinanceDeposit deposit = new FinanceDeposit();
        deposit.setAgencyId(agencyId);
        deposit.setCommercialUsername(commercial);
        deposit.setAmount(counted.total());
        deposit.setSurplusAmount(proposal.surplus());
        deposit.setStatus(FinanceDepositStatus.RECEIVED);
        deposit.setReceivedBy(currentUsername());
        deposit.setBusinessDate(today);
        deposit.setReceivedAt(LocalDateTime.now());
        deposit.setIdempotencyKey(truncate(key, 160));
        deposit.setAuthenticityCode(newAuthenticityCode());
        for (FinanceDepositBill bill : counted.bills()) {
            bill.setDeposit(deposit);
            deposit.getBills().add(bill);
        }
        for (FinanceDepositPayment payment : counted.payments()) {
            payment.setDeposit(deposit);
            deposit.getPayments().add(payment);
        }
        for (DepositAllocator.Line line : proposal.lines()) {
            FinanceDepositAllocation allocation = new FinanceDepositAllocation();
            allocation.setDeposit(deposit);
            allocation.setCommercialUsername(commercial);
            allocation.setBusinessDate(line.date());
            allocation.setCategory(line.category());
            allocation.setAmount(line.amount());
            deposit.getAllocations().add(allocation);
        }
        deposits.saveAndFlush(deposit);
        Long depositId = deposit.getId();
        deposit.setReceiptNumber(documentNumbers.next("VER", agencyId, today, 6)
                .orElseGet(() -> String.format("VRS-%08d", depositId)));
        deposits.save(deposit);
        treasury.postDeposit(deposit);
        if (proposal.surplus().signum() > 0) {
            credits.creditFromDeposit(agencyId, commercial, today, proposal.surplus(), deposit.getId());
        }
        proposal.lines().stream().map(DepositAllocator.Line::date).distinct().forEach(date -> refreshDay(commercial, date));
        proposal.lines().stream().map(DepositAllocator.Line::date).min(LocalDate::compareTo)
                .ifPresent(date -> events.publishEvent(new CashDepositChangedEvent(commercial, date)));
        return detailOf(deposit);
    }

    @Transactional(readOnly = true)
    public PageResponse<FinanceDepositView> list(LocalDate date, Pageable pageable) {
        Long agencyId = requireAgency();
        Pageable sorted = SORT.apply(pageable);
        var page = date == null
                ? deposits.findByAgencyId(agencyId, sorted)
                : deposits.findByAgencyIdAndBusinessDate(agencyId, date, sorted);
        return PageResponse.of(page.map(this::toView));
    }

    @Transactional(readOnly = true)
    public FinanceDepositDetailView detail(Long id) {
        return detailOf(requireOwned(id));
    }

    @Transactional(readOnly = true)
    public DepositVerificationView verify(String code) {
        if (!FinanceAuthenticityCodes.matches(code)) {
            return DepositVerificationView.unknown();
        }
        FinanceDeposit deposit = deposits.findByAuthenticityCode(FinanceAuthenticityCodes.normalize(code)).orElse(null);
        if (deposit == null || !requireAgency().equals(deposit.getAgencyId())) {
            return DepositVerificationView.unknown();
        }
        return new DepositVerificationView(true, "Reçu Elykia.", detailOf(deposit));
    }

    @Transactional
    public FinanceDepositDetailView cancel(Long id, CancelDepositRequest request) {
        if (request == null || !StringUtils.hasText(request.reason())) {
            throw new CustomValidationException("Indiquez le motif de l'annulation.");
        }
        User user = users.getCurrentUser();
        if (!canCancel(user)) {
            throw new CustomValidationException("Vous n'êtes pas autorisé à annuler ce versement.");
        }
        FinanceDeposit deposit = requireOwned(id);
        if (deposit.getStatus() == FinanceDepositStatus.CANCELLED) {
            return detailOf(deposit);
        }
        if (deposit.getIdempotencyKey() != null && deposit.getIdempotencyKey().startsWith("rm-remittance:")) {
            throw new CustomValidationException(
                    "Ce versement vient d'une remise du chef de recouvrement : il ne s'annule pas depuis la caisse commerciale.");
        }
        Integer window = cancellationWindowDays(user);
        long elapsed = ChronoUnit.DAYS.between(deposit.getBusinessDate(), LocalDate.now());
        if (window != null && elapsed > window) {
            throw new CustomValidationException("Le délai d'annulation de " + window + " jours est dépassé.");
        }
        assertDayAllowsCancellation(deposit, user);
        credits.assertDepositReversible(deposit.getId());
        for (FinanceDepositAllocation allocation : deposit.getAllocations()) {
            CommercialCashDay day = days.findByCommercialUsernameAndBusinessDate(
                    deposit.getCommercialUsername(), allocation.getBusinessDate()).orElse(null);
            if (day != null && day.getState() == CommercialCashDayState.SETTLED) {
                throw new CustomValidationException("Une journée déjà soldée ne s'annule pas par ce versement.");
            }
        }
        remittances.assertDepositCancellable(deposit.getAgencyId(), deposit.getBusinessDate());
        treasury.reverseDeposit(deposit);
        credits.reverseDeposit(deposit.getId());
        deposit.setStatus(FinanceDepositStatus.CANCELLED);
        deposits.save(deposit);
        FinanceDepositCancellation cancellation = new FinanceDepositCancellation();
        cancellation.setDepositId(deposit.getId());
        cancellation.setReason(truncate(request.reason().trim(), 500));
        cancellation.setCancelledBy(currentUsername());
        cancellation.setCancelledAt(LocalDateTime.now());
        cancellation.setWindowDays(window);
        cancellations.save(cancellation);
        deposit.getAllocations().stream()
                .map(FinanceDepositAllocation::getBusinessDate)
                .distinct()
                .forEach(date -> refreshDay(deposit.getCommercialUsername(), date));
        deposit.getAllocations().stream().map(FinanceDepositAllocation::getBusinessDate).min(LocalDate::compareTo)
                .ifPresent(date -> events.publishEvent(new CashDepositChangedEvent(deposit.getCommercialUsername(), date)));
        return detailOf(deposit);
    }

    private void assertDayAllowsCancellation(FinanceDeposit deposit, User user) {
        FinanceDay day = financeDays.findByAgencyIdAndBusinessDate(deposit.getAgencyId(), deposit.getBusinessDate()).orElse(null);
        if (day == null || day.getStatus() != FinanceDayStatus.CLOSED) {
            return;
        }
        if (!FinanceAccess.has(user, UserPermissionConstant.FINANCE_DEPOSIT_CANCEL_UNLIMITED)) {
            throw new CustomValidationException("Cette journée de caisse est close.");
        }
        FinanceDayRegularization trace = new FinanceDayRegularization();
        trace.setAgencyId(deposit.getAgencyId());
        trace.setBusinessDate(deposit.getBusinessDate());
        trace.setReason("Annulation d'un versement sur une journée close");
        trace.setRecordedBy(currentUsername());
        trace.setRecordedAt(LocalDateTime.now());
        regularizations.save(trace);
    }

    private void refreshDay(String commercial, LocalDate date) {
        CommercialCashDay day = days.findByCommercialUsernameAndBusinessDate(commercial, date).orElse(null);
        if (day == null) {
            return;
        }
        BigDecimal due = entries.sumAmount(commercial, date);
        BigDecimal deposited = allocations.sumAmount(commercial, date, FinanceDepositStatus.RECEIVED);
        CommercialCashDayBalances.apply(day, due, deposited);
        days.save(day);
    }

    private List<DepositAllocator.Slice> slices(Long agencyId, String commercial) {
        List<DepositAllocator.Slice> slices = new ArrayList<>();
        for (CommercialCashDay day : days.findByAgencyIdAndCommercialUsernameAndStateInOrderByBusinessDateAsc(
                agencyId, commercial, OPENABLE)) {
            Map<CommercialCashCategory, BigDecimal> due = sums(entries.sumByCategory(commercial, day.getBusinessDate()));
            Map<CommercialCashCategory, BigDecimal> paid = sums(allocations.sumByCategory(
                    commercial, day.getBusinessDate(), FinanceDepositStatus.RECEIVED));
            for (CommercialCashCategory category : DepositAllocator.ORDER) {
                BigDecimal remaining = due.getOrDefault(category, BigDecimal.ZERO)
                        .subtract(paid.getOrDefault(category, BigDecimal.ZERO));
                if (remaining.signum() > 0) {
                    slices.add(new DepositAllocator.Slice(day.getBusinessDate(), category, remaining));
                }
            }
        }
        return slices;
    }

    private List<DepositDayRemainingView> remainingDays(Long agencyId, String commercial, List<DepositAllocator.Slice> slices) {
        List<DepositDayRemainingView> views = new ArrayList<>();
        for (CommercialCashDay day : days.findByAgencyIdAndCommercialUsernameAndStateInOrderByBusinessDateAsc(
                agencyId, commercial, OPENABLE)) {
            BigDecimal credit = remaining(slices, day.getBusinessDate(), CommercialCashCategory.CREDIT);
            BigDecimal tontine = remaining(slices, day.getBusinessDate(), CommercialCashCategory.TONTINE);
            BigDecimal adhesion = remaining(slices, day.getBusinessDate(), CommercialCashCategory.ADHESION);
            BigDecimal membershipFee = remaining(slices, day.getBusinessDate(), CommercialCashCategory.TONTINE_MEMBERSHIP_FEE);
            BigDecimal field = remaining(slices, day.getBusinessDate(), CommercialCashCategory.FIELD_CONTROL);
            BigDecimal total = credit.add(tontine).add(adhesion).add(membershipFee).add(field);
            if (total.signum() > 0) {
                views.add(new DepositDayRemainingView(
                        day.getBusinessDate(), day.getState().name(), credit, tontine, adhesion, membershipFee, field, total));
            }
        }
        return views;
    }

    private static BigDecimal remaining(List<DepositAllocator.Slice> slices, LocalDate date, CommercialCashCategory category) {
        return slices.stream()
                .filter(slice -> slice.date().equals(date) && slice.category() == category)
                .map(DepositAllocator.Slice::remaining)
                .findFirst()
                .orElse(BigDecimal.ZERO.setScale(2));
    }

    private Counted count(ReceiveDepositRequest request) {
        List<FinanceDepositBill> bills = new ArrayList<>();
        BigDecimal cash = BigDecimal.ZERO.setScale(2);
        if (request != null && request.bills() != null) {
            for (BillLineRequest line : request.bills()) {
                if (line == null || line.quantity() == null || line.quantity() == 0) {
                    continue;
                }
                if (line.quantity() < 0 || line.faceValue() == null) {
                    throw new CustomValidationException("Une ligne de billetage est invalide.");
                }
                DenominationKind kind = parseKind(line.kind());
                if (!DepositDenominations.allowed(line.faceValue(), kind)) {
                    throw new CustomValidationException("Le billetage ne correspond pas à une coupure connue.");
                }
                BigDecimal amount = BigDecimal.valueOf(line.faceValue().longValue())
                        .multiply(BigDecimal.valueOf(line.quantity()))
                        .setScale(2);
                FinanceDepositBill bill = new FinanceDepositBill();
                bill.setFaceValue(line.faceValue());
                bill.setKind(kind);
                bill.setQuantity(line.quantity());
                bill.setAmount(amount);
                bills.add(bill);
                cash = cash.add(amount);
            }
        }
        List<FinanceDepositPayment> payments = new ArrayList<>();
        if (cash.signum() > 0) {
            FinanceDepositPayment cashPayment = new FinanceDepositPayment();
            cashPayment.setMode(FinancePaymentMode.CASH);
            cashPayment.setAmount(cash);
            payments.add(cashPayment);
        }
        BigDecimal mobile = BigDecimal.ZERO.setScale(2);
        if (request != null && request.mobilePayments() != null) {
            for (MobilePaymentRequest line : request.mobilePayments()) {
                if (line == null || line.amount() == null || line.amount().signum() == 0) {
                    continue;
                }
                BigDecimal amount = CommercialCashDayBalances.scale(line.amount());
                if (amount.signum() < 0) {
                    throw new CustomValidationException("Un montant Mobile Money est invalide.");
                }
                FinancePaymentMode mode = parseMode(line.mode());
                if (mode == FinancePaymentMode.CASH) {
                    throw new CustomValidationException("Les espèces se comptent dans le billetage.");
                }
                if (!StringUtils.hasText(line.reference())) {
                    throw new CustomValidationException(mode == FinancePaymentMode.FLOOZ
                            ? "La référence Flooz est obligatoire."
                            : "La référence Mixx by Yas est obligatoire.");
                }
                FinanceDepositPayment payment = new FinanceDepositPayment();
                payment.setMode(mode);
                payment.setAmount(amount);
                payment.setReference(truncate(line.reference().trim(), 120));
                payments.add(payment);
                mobile = mobile.add(amount);
            }
        }
        return new Counted(bills, payments, cash.add(mobile));
    }

    private FinanceDeposit requireOwned(Long id) {
        FinanceDeposit deposit = deposits.findById(id)
                .orElseThrow(() -> new CustomValidationException("Ce versement est introuvable."));
        if (!requireAgency().equals(deposit.getAgencyId())) {
            throw new CustomValidationException("Ce versement est introuvable.");
        }
        return deposit;
    }

    private FinanceDepositDetailView detailOf(FinanceDeposit deposit) {
        String reason = cancellations.findByDepositId(deposit.getId()).map(FinanceDepositCancellation::getReason).orElse(null);
        return new FinanceDepositDetailView(
                toView(deposit, reason),
                deposit.getPayments().stream()
                        .map(payment -> new DepositPaymentView(payment.getMode().name(), payment.getAmount(), payment.getReference()))
                        .toList(),
                deposit.getBills().stream()
                        .map(bill -> new DepositBillView(bill.getFaceValue(), bill.getKind().name(), bill.getQuantity(), bill.getAmount()))
                        .toList(),
                deposit.getAllocations().stream()
                        .map(line -> new DepositAllocationView(line.getBusinessDate(), line.getCategory().name(), line.getAmount()))
                        .toList());
    }

    private FinanceDepositView toView(FinanceDeposit deposit) {
        String reason = cancellations.findByDepositId(deposit.getId()).map(FinanceDepositCancellation::getReason).orElse(null);
        return toView(deposit, reason);
    }

    private FinanceDepositView toView(FinanceDeposit deposit, String reason) {
        return new FinanceDepositView(
                deposit.getId(),
                deposit.getReceiptNumber(),
                deposit.getAuthenticityCode(),
                deposit.getCommercialUsername(),
                deposit.getBusinessDate(),
                deposit.getReceivedAt(),
                deposit.getReceivedBy(),
                deposit.getStatus().name(),
                deposit.getAmount(),
                deposit.getSurplusAmount(),
                reason);
    }

    private DepositAllocationView toAllocationView(DepositAllocator.Line line) {
        return new DepositAllocationView(line.date(), line.category().name(), line.amount());
    }

    private List<DepositAllocator.Line> toLines(List<AllocationLineRequest> requested) {
        if (requested == null) {
            return List.of();
        }
        List<DepositAllocator.Line> lines = new ArrayList<>();
        for (AllocationLineRequest line : requested) {
            if (line == null) {
                continue;
            }
            lines.add(new DepositAllocator.Line(line.businessDate(), parseCategory(line.category()), line.amount()));
        }
        return lines;
    }

    private String newAuthenticityCode() {
        for (int attempt = 0; attempt < 5; attempt++) {
            String code = FinanceAuthenticityCodes.generate();
            if (!deposits.existsByAuthenticityCode(code)) {
                return code;
            }
        }
        throw new CustomValidationException("Le reçu n'a pas pu recevoir son code. Recommencez.");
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

    private static boolean canCancel(User user) {
        return FinanceAccess.has(user, UserPermissionConstant.FINANCE_DEPOSIT_CANCEL)
                || FinanceAccess.has(user, UserPermissionConstant.FINANCE_DEPOSIT_CANCEL_EXTENDED)
                || FinanceAccess.has(user, UserPermissionConstant.FINANCE_DEPOSIT_CANCEL_UNLIMITED);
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

    private static String requireCommercial(ReceiveDepositRequest request) {
        if (request == null || !StringUtils.hasText(request.commercialUsername())) {
            throw new CustomValidationException("Indiquez le commercial.");
        }
        return request.commercialUsername().trim();
    }

    private static Map<CommercialCashCategory, BigDecimal> sums(List<Object[]> rows) {
        Map<CommercialCashCategory, BigDecimal> totals = new EnumMap<>(CommercialCashCategory.class);
        if (rows == null) {
            return totals;
        }
        for (Object[] row : rows) {
            totals.put((CommercialCashCategory) row[0], CommercialCashDayBalances.scale((BigDecimal) row[1]));
        }
        return totals;
    }

    private static DenominationKind parseKind(String kind) {
        try {
            return DenominationKind.valueOf(kind == null ? "" : kind.trim());
        } catch (IllegalArgumentException ex) {
            throw new CustomValidationException("Le billetage ne correspond pas à une coupure connue.");
        }
    }

    private static FinancePaymentMode parseMode(String mode) {
        try {
            return FinancePaymentMode.valueOf(mode == null ? "" : mode.trim());
        } catch (IllegalArgumentException ex) {
            throw new CustomValidationException("Le mode de paiement est inconnu.");
        }
    }

    private static CommercialCashCategory parseCategory(String category) {
        try {
            return CommercialCashCategory.valueOf(category == null ? "" : category.trim());
        } catch (IllegalArgumentException ex) {
            throw new CustomValidationException("La catégorie de ventilation est inconnue.");
        }
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    private record Counted(List<FinanceDepositBill> bills, List<FinanceDepositPayment> payments, BigDecimal total) {
    }
}
