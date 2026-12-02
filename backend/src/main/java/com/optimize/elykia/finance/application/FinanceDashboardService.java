package com.optimize.elykia.finance.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.service.ParameterService;
import com.optimize.elykia.finance.domain.CashGapStatus;
import com.optimize.elykia.finance.domain.CommercialCashDay;
import com.optimize.elykia.finance.domain.CommercialCashDayState;
import com.optimize.elykia.finance.domain.ExpenseType;
import com.optimize.elykia.finance.domain.FinanceDay;
import com.optimize.elykia.finance.domain.FinanceDayStatus;
import com.optimize.elykia.finance.domain.FinanceMonthStatus;
import com.optimize.elykia.finance.domain.RemittanceStatus;
import com.optimize.elykia.finance.domain.TreasuryAccount;
import com.optimize.elykia.finance.domain.TreasuryAccountClosure;
import com.optimize.elykia.finance.infrastructure.persistence.CashGapRepository;
import com.optimize.elykia.finance.infrastructure.persistence.CommercialCashDayRepository;
import com.optimize.elykia.finance.infrastructure.persistence.ExpenseRepository;
import com.optimize.elykia.finance.infrastructure.persistence.ExpenseTypeRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDayRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceManagerRemittanceRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceMonthClosureRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceSessionRemittanceRepository;
import com.optimize.elykia.finance.infrastructure.persistence.TreasuryAccountClosureRepository;
import com.optimize.elykia.finance.infrastructure.persistence.TreasuryAccountRepository;
import com.optimize.elykia.finance.infrastructure.persistence.TreasuryMovementRepository;
import com.optimize.elykia.finance.web.dto.FinanceAttentionView;
import com.optimize.elykia.finance.web.dto.FinanceDashboardView;
import com.optimize.elykia.finance.web.dto.TreasuryBalanceView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class FinanceDashboardService {

    private final CommercialCashDayRepository commercialDays;
    private final CashGapRepository gaps;
    private final FinanceSessionRemittanceRepository sessions;
    private final FinanceManagerRemittanceRepository remittances;
    private final FinanceDayRepository days;
    private final FinanceMonthClosureRepository months;
    private final TreasuryAccountRepository accounts;
    private final TreasuryMovementRepository movements;
    private final TreasuryAccountClosureRepository closures;
    private final ExpenseRepository expenses;
    private final ExpenseTypeRepository types;
    private final ParameterService parameters;

    public FinanceDashboardService(
            CommercialCashDayRepository commercialDays,
            CashGapRepository gaps,
            FinanceSessionRemittanceRepository sessions,
            FinanceManagerRemittanceRepository remittances,
            FinanceDayRepository days,
            FinanceMonthClosureRepository months,
            TreasuryAccountRepository accounts,
            TreasuryMovementRepository movements,
            TreasuryAccountClosureRepository closures,
            ExpenseRepository expenses,
            ExpenseTypeRepository types,
            ParameterService parameters) {
        this.commercialDays = commercialDays;
        this.gaps = gaps;
        this.sessions = sessions;
        this.remittances = remittances;
        this.days = days;
        this.months = months;
        this.accounts = accounts;
        this.movements = movements;
        this.closures = closures;
        this.expenses = expenses;
        this.types = types;
        this.parameters = parameters;
    }

    public FinanceDashboardView dashboard() {
        Long agencyId = AgencyContext.getCurrentAgencyId();
        if (agencyId == null) {
            throw new CustomValidationException("Aucune agence n'est sélectionnée.");
        }
        LocalDate today = LocalDate.now();
        LocalDate yesterday = today.minusDays(1);
        BigDecimal due = BigDecimal.ZERO;
        BigDecimal deposited = BigDecimal.ZERO;
        for (CommercialCashDay day : commercialDays.findAllByAgencyIdAndBusinessDate(agencyId, today)) {
            due = due.add(money(day.getAmountDue()));
            deposited = deposited.add(money(day.getAmountDeposited()));
        }
        long unsettled = commercialDays.countByAgencyIdAndBusinessDateAndStateIn(
                agencyId, today, List.of(CommercialCashDayState.OPEN, CommercialCashDayState.GAP_PENDING));
        long openGaps = gaps.countByAgencyIdAndStatus(agencyId, CashGapStatus.OPEN);
        long agedGaps = gaps.countByAgencyIdAndStatusAndBusinessDateBefore(
                agencyId, CashGapStatus.OPEN, today.minusDays(2));
        long pendingSessions = sessions.countByAgencyIdAndStatus(agencyId, RemittanceStatus.PENDING);
        long pendingRemittances = remittances.countByAgencyIdAndStatus(agencyId, RemittanceStatus.PENDING);
        boolean yesterdayClosed = yesterdayIsClosed(agencyId, yesterday);
        boolean previousClosed = months.existsByAgencyIdAndMonthStartAndStatus(
                agencyId, YearMonth.from(today).minusMonths(1).atDay(1), FinanceMonthStatus.CLOSED);
        List<TreasuryBalanceView> balances = balances(agencyId);
        List<FinanceAttentionView> attentions = attentions(
                agencyId, today, openGaps, agedGaps, pendingSessions, pendingRemittances,
                yesterdayClosed, previousClosed, balances);
        return new FinanceDashboardView(
                due.setScale(2, RoundingMode.HALF_UP),
                deposited.setScale(2, RoundingMode.HALF_UP),
                unsettled,
                openGaps,
                money(gaps.sumRemaining(agencyId, CashGapStatus.OPEN)).setScale(2, RoundingMode.HALF_UP),
                pendingSessions,
                pendingRemittances,
                yesterdayClosed,
                previousClosed,
                balances,
                attentions);
    }

    private boolean yesterdayIsClosed(Long agencyId, LocalDate yesterday) {
        FinanceDay day = days.findByAgencyIdAndBusinessDate(agencyId, yesterday).orElse(null);
        if (day != null && day.getStatus() == FinanceDayStatus.CLOSED) {
            return true;
        }
        return commercialDays.findAllByAgencyIdAndBusinessDate(agencyId, yesterday).isEmpty();
    }

    private List<TreasuryBalanceView> balances(Long agencyId) {
        List<TreasuryBalanceView> rows = new ArrayList<>();
        for (TreasuryAccount account : accounts.findByAgencyIdAndActiveTrueOrderByIdAsc(agencyId)) {
            BigDecimal balance = money(movements.sumIncoming(account.getId()))
                    .subtract(money(movements.sumOutgoing(account.getId())))
                    .setScale(2, RoundingMode.HALF_UP);
            TreasuryAccountClosure last = closures.findFirstByAccountIdOrderByBusinessDateDesc(account.getId()).orElse(null);
            BigDecimal gap = last == null ? null : last.getGapAmount();
            rows.add(new TreasuryBalanceView(account.getKind().name(), account.getLabel(), balance, gap));
        }
        return rows;
    }

    private List<FinanceAttentionView> attentions(
            Long agencyId,
            LocalDate today,
            long openGaps,
            long agedGaps,
            long pendingSessions,
            long pendingRemittances,
            boolean yesterdayClosed,
            boolean previousClosed,
            List<TreasuryBalanceView> balances) {
        List<FinanceAttentionView> rows = new ArrayList<>();
        if (agedGaps > 0) {
            rows.add(new FinanceAttentionView(
                    agedGaps + " écart(s) sans décision depuis plus de 2 jours.", "/finance/gaps"));
        } else if (openGaps > 0) {
            rows.add(new FinanceAttentionView(openGaps + " écart(s) sans décision.", "/finance/gaps"));
        }
        if (!yesterdayClosed) {
            rows.add(new FinanceAttentionView("La journée d'hier n'est pas arrêtée.", "/finance/day-close"));
        }
        int closeDays = closeDays();
        if (today.getDayOfMonth() > closeDays && !previousClosed) {
            rows.add(new FinanceAttentionView(
                    "Le mois précédent n'est pas clos. La clôture se fait avant le " + closeDays + " du mois suivant.",
                    "/finance/month-close"));
        }
        if (pendingRemittances > 0) {
            rows.add(new FinanceAttentionView(
                    pendingRemittances + " remise(s) au gestionnaire en attente.", "/finance/remittances"));
        }
        if (pendingSessions > 0) {
            rows.add(new FinanceAttentionView(
                    pendingSessions + " remise(s) de caisse en attente.", "/finance/remittances"));
        }
        for (TreasuryBalanceView balance : balances) {
            if (balance.countGap() != null && balance.countGap().signum() != 0) {
                rows.add(new FinanceAttentionView(
                        "Le dernier comptage de " + balance.label() + " diffère du solde.", "/finance/day-close"));
            }
        }
        YearMonth month = YearMonth.from(today);
        long missing = expenses.countMissingReceipt(agencyId, month.atDay(1), month.atEndOfMonth());
        if (missing > 0) {
            rows.add(new FinanceAttentionView(
                    missing + " dépense(s) du mois dépassent le seuil sans photo du reçu.", "/finance/expenses"));
        }
        for (ExpenseType type : types.findAll()) {
            if (type.getMonthlyBudget() == null || type.getId() == null) {
                continue;
            }
            BigDecimal spent = money(expenses.sumPaidForType(
                    agencyId, type.getId(), month.atDay(1), month.atEndOfMonth()));
            if (spent.compareTo(type.getMonthlyBudget()) > 0) {
                rows.add(new FinanceAttentionView(
                        "Le budget du mois est dépassé pour " + type.getName() + ".", "/finance/expenses"));
            }
        }
        return rows;
    }

    private int closeDays() {
        String raw = parameters.getValue("FINANCE_MONTH_CLOSE_DAYS");
        if (!StringUtils.hasText(raw)) {
            return 5;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException ex) {
            return 5;
        }
    }

    private static BigDecimal money(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
