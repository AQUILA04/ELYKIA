package com.optimize.elykia.tontine.domain;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;

/**
 * Solde net de fin de session si chaque mois est cotisé en entier :
 * 31 jours dont 1 jour de part société, donc 30 fois la mise du mois.
 * Arithmétique exacte {@link BigDecimal} et horloge injectée ({@link Clock}).
 */
@Component
public class TontineProjectedBalanceCalculator {

    public static final int NET_DAYS_PER_MONTH = 30;
    public static final int MAX_MONTHS = 10;
    public static final double MONEY_TOLERANCE = 0.001;

    private final TontineAmountHistoryHelper amountHelper;
    private final Clock clock;

    @Autowired
    public TontineProjectedBalanceCalculator(TontineAmountHistoryHelper amountHelper, Clock clock) {
        this.amountHelper = amountHelper;
        this.clock = clock != null ? clock : Clock.systemDefaultZone();
    }

    /** Constructeur de commodité pour les tests unitaires sans contexte Spring. */
    public TontineProjectedBalanceCalculator(TontineAmountHistoryHelper amountHelper) {
        this(amountHelper, Clock.systemDefaultZone());
    }

    public static boolean exceeds(double amount, double ceiling) {
        return TontineMoney.exceeds(TontineMoney.of(amount), TontineMoney.of(ceiling));
    }

    public static boolean exceeds(BigDecimal amount, BigDecimal ceiling) {
        return TontineMoney.exceeds(amount, ceiling);
    }

    public double project(TontineMember member) {
        return projectExact(member, LocalDate.now(clock)).doubleValue();
    }

    public double project(TontineMember member, LocalDate asOf) {
        return projectExact(member, asOf).doubleValue();
    }

    public BigDecimal projectExact(TontineMember member) {
        return projectExact(member, LocalDate.now(clock));
    }

    /**
     * Plafond du panier : le plus grand du solde prévisionnel et du solde net disponible (décision q. 6).
     */
    public BigDecimal projectExact(TontineMember member, LocalDate asOf) {
        if (member == null || member.getTontineSession() == null) {
            return TontineMoney.ZERO;
        }
        BigDecimal available = TontineMoney.of(member.getAvailableContribution());
        BigDecimal estimated = TontineMoney.subtract(estimateExact(member, asOf), societyShareIncreaseExact(member));
        return TontineMoney.max(estimated, available);
    }

    static double societyShareIncrease(TontineMember member) {
        return societyShareIncreaseExact(member).doubleValue();
    }

    static BigDecimal societyShareIncreaseExact(TontineMember member) {
        if (member.getSocietyShareOverride() == null) {
            return TontineMoney.ZERO;
        }
        BigDecimal effective = TontineMoney.of(member.getSocietyShare());
        BigDecimal computed = member.getSocietyShareComputed() != null
                ? TontineMoney.of(member.getSocietyShareComputed())
                : effective;
        return TontineMoney.maxZero(TontineMoney.subtract(effective, computed));
    }

    private BigDecimal estimateExact(TontineMember member, LocalDate asOf) {
        TontineSession session = member.getTontineSession();
        LocalDate end = session.effectiveEndDate();
        if (session.getStartDate() == null || end == null) {
            return TontineMoney.ZERO;
        }
        LocalDate start = amountHelper.getEffectiveMemberStartDate(member);
        if (start == null || start.isAfter(end)) {
            return TontineMoney.ZERO;
        }

        boolean historyOnly = isHistoryOnly(session, asOf, end);
        YearMonth cursor = YearMonth.from(start);
        YearMonth last = YearMonth.from(end);
        BigDecimal total = TontineMoney.ZERO;
        int counted = 0;
        while (!cursor.isAfter(last) && counted < MAX_MONTHS) {
            double stake = amountHelper.stakeForMonth(
                    member.getAmount(),
                    member.getAmountHistory(),
                    cursor,
                    historyOnly);
            total = TontineMoney.add(total, TontineMoney.multiply(TontineMoney.of(stake), NET_DAYS_PER_MONTH));
            cursor = cursor.plusMonths(1);
            counted++;
        }
        return total;
    }

    private boolean isHistoryOnly(TontineSession session, LocalDate asOf, LocalDate sessionEnd) {
        TontineSessionStatus status = session.getStatus();
        if (status == TontineSessionStatus.CLOSED || status == TontineSessionStatus.ENDED) {
            return true;
        }
        return asOf != null && sessionEnd != null && asOf.isAfter(sessionEnd);
    }
}
