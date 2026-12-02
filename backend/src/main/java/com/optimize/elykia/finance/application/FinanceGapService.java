package com.optimize.elykia.finance.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.common.securities.service.ParameterService;
import com.optimize.elykia.finance.api.CashDebtPort;
import com.optimize.elykia.finance.domain.CashGap;
import com.optimize.elykia.finance.domain.CashGapDecision;
import com.optimize.elykia.finance.domain.CashGapStatus;
import com.optimize.elykia.finance.domain.CommercialCashDay;
import com.optimize.elykia.finance.domain.CommercialCashDayState;
import com.optimize.elykia.finance.infrastructure.persistence.CashGapRepository;
import com.optimize.elykia.finance.infrastructure.persistence.CommercialCashDayRepository;
import com.optimize.elykia.finance.web.dto.CashGapView;
import com.optimize.elykia.finance.web.dto.GapDecisionRequest;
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
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;

@Service
@Transactional
public class FinanceGapService {

    private static final String MAX_DEFER = "FINANCE_GAP_MAX_DEFER_DAYS";
    private static final SortWhitelist SORT = SortWhitelist.of("businessDate", "commercialUsername", "amount", "status");
    private static final EnumSet<CommercialCashDayState> OPEN_DAYS = EnumSet.of(
            CommercialCashDayState.OPEN, CommercialCashDayState.GAP_PENDING, CommercialCashDayState.DEFERRED);

    private final CashGapRepository gaps;
    private final CommercialCashDayRepository days;
    private final CreditBalanceService credits;
    private final CashDebtPort debts;
    private final ParameterService parameters;
    private final UserService users;

    public FinanceGapService(
            CashGapRepository gaps,
            CommercialCashDayRepository days,
            CreditBalanceService credits,
            CashDebtPort debts,
            ParameterService parameters,
            UserService users) {
        this.gaps = gaps;
        this.days = days;
        this.credits = credits;
        this.debts = debts;
        this.parameters = parameters;
        this.users = users;
    }

    public PageResponse<CashGapView> list(Pageable pageable) {
        Long agencyId = requireAgency();
        sync(agencyId);
        return PageResponse.of(gaps.findByAgencyId(agencyId, SORT.apply(pageable)).map(this::toView));
    }

    public CashGapView decide(Long id, GapDecisionRequest request) {
        if (request == null || !StringUtils.hasText(request.decision())) {
            throw new CustomValidationException("Indiquez la décision.");
        }
        CashGapDecision decision = parse(request.decision());
        Long agencyId = requireAgency();
        CashGap gap = gaps.findById(id).orElseThrow(() -> new CustomValidationException("Cet écart est introuvable."));
        if (!agencyId.equals(gap.getAgencyId())) {
            throw new CustomValidationException("Cet écart est introuvable.");
        }
        if (gap.getStatus() == CashGapStatus.DECIDED) {
            throw new CustomValidationException("Cet écart est déjà décidé.");
        }
        assertCanDecide(decision);
        CommercialCashDay day = days.findByCommercialUsernameAndBusinessDate(
                gap.getCommercialUsername(), gap.getBusinessDate()).orElse(null);
        refreshAmount(gap, day);
        BigDecimal remaining = remaining(gap);
        if (remaining.signum() <= 0 && decision != CashGapDecision.APPLY_CREDIT) {
            closeAsCovered(gap, day);
            return toView(gaps.save(gap));
        }
        String note = request.note() == null ? "" : request.note().trim();
        switch (decision) {
            case DEFER -> defer(gap, day, request.deferUntil(), note);
            case APPLY_CREDIT -> applyCredit(gap, day, note);
            case DEBT -> constituteDebt(gap, day, remaining, note);
            case WRITE_OFF -> writeOff(gap, day, note);
        }
        return toView(gaps.save(gap));
    }

    private void sync(Long agencyId) {
        LocalDate today = LocalDate.now();
        for (CashGap gap : gaps.findByAgencyIdAndStatusNot(agencyId, CashGapStatus.DECIDED)) {
            if (gap.getStatus() == CashGapStatus.DEFERRED) {
                CommercialCashDay deferredDay = days.findByCommercialUsernameAndBusinessDate(
                        gap.getCommercialUsername(), gap.getBusinessDate()).orElse(null);
                if (deferredDay != null && CommercialCashDayBalances.scale(deferredDay.getGapAmount()).signum() <= 0) {
                    // Le commercial a payé l'écart reporté avant l'échéance.
                    gap.setNote("Couvert par un versement avant l'échéance du report.");
                    closeAsCovered(gap, deferredDay);
                    gaps.save(gap);
                    continue;
                }
            }
            if (gap.getStatus() == CashGapStatus.DEFERRED
                    && gap.getDeferUntil() != null
                    && gap.getDeferUntil().isBefore(today)) {
                gap.setStatus(CashGapStatus.OPEN);
                days.findByCommercialUsernameAndBusinessDate(gap.getCommercialUsername(), gap.getBusinessDate())
                        .ifPresent(day -> {
                            day.setState(CommercialCashDayState.GAP_PENDING);
                            days.save(day);
                        });
                gaps.save(gap);
            }
        }
        List<CommercialCashDay> open = days.findByAgencyIdAndStateIn(agencyId, OPEN_DAYS).stream()
                .sorted(Comparator.comparing(CommercialCashDay::getBusinessDate))
                .toList();
        for (CommercialCashDay day : open) {
            BigDecimal live = CommercialCashDayBalances.scale(day.getGapAmount());
            if (live.signum() <= 0) {
                continue;
            }
            CashGap gap = gaps.findByAgencyIdAndCommercialUsernameAndBusinessDate(
                    agencyId, day.getCommercialUsername(), day.getBusinessDate()).orElse(null);
            if (gap == null) {
                gap = new CashGap();
                gap.setAgencyId(agencyId);
                gap.setCommercialUsername(day.getCommercialUsername());
                gap.setBusinessDate(day.getBusinessDate());
                gap.setAmount(live);
                gap.setCoveredAmount(BigDecimal.ZERO.setScale(2));
                gap.setStatus(CashGapStatus.OPEN);
                gaps.saveAndFlush(gap);
            } else if (gap.getStatus() == CashGapStatus.DECIDED || gap.getStatus() == CashGapStatus.DEFERRED) {
                continue;
            } else {
                refreshAmount(gap, day);
            }
            applyCredit(gap, day, "Imputation automatique de l'avoir");
            gaps.save(gap);
        }
    }

    private void refreshAmount(CashGap gap, CommercialCashDay day) {
        if (day == null || gap.getStatus() == CashGapStatus.DECIDED) {
            return;
        }
        BigDecimal live = CommercialCashDayBalances.scale(day.getGapAmount());
        BigDecimal covered = CommercialCashDayBalances.scale(gap.getCoveredAmount());
        if (live.compareTo(covered) >= 0) {
            gap.setAmount(live);
        }
    }

    private void applyCredit(CashGap gap, CommercialCashDay day, String note) {
        BigDecimal remaining = remaining(gap);
        if (remaining.signum() <= 0) {
            closeAsCovered(gap, day);
            return;
        }
        String sourceId = "gap-" + gap.getId() + "-" + gap.getCoveredAmount().movePointRight(2).toBigInteger();
        BigDecimal taken = credits.take(
                gap.getAgencyId(), gap.getCommercialUsername(), gap.getBusinessDate(), remaining, sourceId, note);
        if (taken.signum() > 0) {
            gap.setCoveredAmount(CommercialCashDayBalances.scale(gap.getCoveredAmount()).add(taken));
        }
        if (remaining(gap).signum() <= 0) {
            gap.setStatus(CashGapStatus.DECIDED);
            gap.setDecision(CashGapDecision.APPLY_CREDIT);
            gap.setNote(note);
            gap.setDecidedBy(currentUsername());
            gap.setDecidedAt(LocalDateTime.now());
            if (day != null) {
                day.setState(CommercialCashDayState.SETTLED);
                days.save(day);
            }
            return;
        }
        if (gap.getStatus() != CashGapStatus.DEFERRED && day != null && day.getState() != CommercialCashDayState.DEFERRED) {
            day.setState(CommercialCashDayState.GAP_PENDING);
            days.save(day);
        }
    }

    private void defer(CashGap gap, CommercialCashDay day, LocalDate until, String note) {
        if (!StringUtils.hasText(note)) {
            throw new CustomValidationException("Indiquez le motif du report.");
        }
        if (until == null || !until.isAfter(LocalDate.now())) {
            throw new CustomValidationException("Indiquez une date limite après aujourd'hui.");
        }
        int max = maxDeferDays();
        if (until.isAfter(LocalDate.now().plusDays(max))) {
            throw new CustomValidationException("Le report ne peut pas dépasser " + max + " jours.");
        }
        gap.setStatus(CashGapStatus.DEFERRED);
        gap.setDecision(CashGapDecision.DEFER);
        gap.setDeferUntil(until);
        gap.setNote(note);
        gap.setDecidedBy(currentUsername());
        gap.setDecidedAt(LocalDateTime.now());
        if (day != null) {
            day.setState(CommercialCashDayState.DEFERRED);
            days.save(day);
        }
    }

    private void constituteDebt(CashGap gap, CommercialCashDay day, BigDecimal remaining, String note) {
        if (!StringUtils.hasText(note)) {
            throw new CustomValidationException("Indiquez le motif de la dette.");
        }
        String reference = debts.openShortage(gap.getCommercialUsername(), gap.getBusinessDate(), remaining, note);
        gap.setStatus(CashGapStatus.DECIDED);
        gap.setDecision(CashGapDecision.DEBT);
        gap.setDebtReference(reference);
        gap.setNote(note);
        gap.setDecidedBy(currentUsername());
        gap.setDecidedAt(LocalDateTime.now());
        if (day != null) {
            day.setState(CommercialCashDayState.SETTLED);
            days.save(day);
        }
    }

    private void writeOff(CashGap gap, CommercialCashDay day, String note) {
        if (!StringUtils.hasText(note)) {
            throw new CustomValidationException("Indiquez le motif de l'accord.");
        }
        gap.setStatus(CashGapStatus.DECIDED);
        gap.setDecision(CashGapDecision.WRITE_OFF);
        gap.setNote(note);
        gap.setDecidedBy(currentUsername());
        gap.setDecidedAt(LocalDateTime.now());
        if (day != null) {
            day.setState(CommercialCashDayState.SETTLED);
            days.save(day);
        }
    }

    private void closeAsCovered(CashGap gap, CommercialCashDay day) {
        gap.setStatus(CashGapStatus.DECIDED);
        gap.setDecision(CashGapDecision.APPLY_CREDIT);
        gap.setDecidedBy(currentUsername());
        gap.setDecidedAt(LocalDateTime.now());
        if (day != null && day.getState() != CommercialCashDayState.DEPOSITED) {
            day.setState(CommercialCashDayState.SETTLED);
            days.save(day);
        }
    }

    private void assertCanDecide(CashGapDecision decision) {
        User user = users.getCurrentUser();
        if (decision == CashGapDecision.WRITE_OFF) {
            if (!FinanceAccess.has(user, UserPermissionConstant.FINANCE_GAP_WRITE_OFF)) {
                throw new CustomValidationException("Vous n'êtes pas autorisé à accorder cet écart.");
            }
            return;
        }
        if (!FinanceAccess.has(user, UserPermissionConstant.FINANCE_GAP_DECIDE)) {
            throw new CustomValidationException("Vous n'êtes pas autorisé à décider cet écart.");
        }
    }

    private int maxDeferDays() {
        String value = parameters.getValue(MAX_DEFER);
        if (!StringUtils.hasText(value)) {
            return 30;
        }
        try {
            return Math.max(1, Integer.parseInt(value.trim()));
        } catch (NumberFormatException ex) {
            return 30;
        }
    }

    private static CashGapDecision parse(String raw) {
        try {
            return CashGapDecision.valueOf(raw.trim());
        } catch (IllegalArgumentException ex) {
            throw new CustomValidationException("Cette décision n'existe pas.");
        }
    }

    private static BigDecimal remaining(CashGap gap) {
        return CommercialCashDayBalances.scale(gap.getAmount())
                .subtract(CommercialCashDayBalances.scale(gap.getCoveredAmount()));
    }

    private CashGapView toView(CashGap gap) {
        LocalDate today = LocalDate.now();
        boolean overdue = gap.getDeferUntil() != null && gap.getDeferUntil().isBefore(today)
                && gap.getStatus() == CashGapStatus.OPEN;
        return new CashGapView(
                gap.getId(),
                gap.getCommercialUsername(),
                gap.getBusinessDate(),
                gap.getAmount(),
                gap.getCoveredAmount(),
                remaining(gap),
                gap.getStatus().name(),
                gap.getDecision() == null ? null : gap.getDecision().name(),
                gap.getDeferUntil(),
                gap.getDebtReference(),
                gap.getNote(),
                overdue);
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
