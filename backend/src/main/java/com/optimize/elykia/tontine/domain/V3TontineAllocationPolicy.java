package com.optimize.elykia.tontine.domain;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.util.TontineParameterConstant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * V3 (politique unique cible, décision q. 3) : une mise société est prélevée dès qu'un mois de cotisation
 * est entamé (même sans 31 jours), puis une mise supplémentaire à chaque nouveau bloc de 31 jours collectés
 * dans ce mois (32e jour, 63e jour, 94e jour...). Arithmétique exacte {@link BigDecimal} (lot 3).
 */
@Component
@RequiredArgsConstructor
public class V3TontineAllocationPolicy implements TontineAllocationPolicy {

    static final int DAYS_PER_BLOCK = 31;
    private static final BigDecimal BLOCK_DAYS = BigDecimal.valueOf(DAYS_PER_BLOCK);

    private final TontineAmountHistoryHelper amountHelper;

    @Override
    public String version() {
        return TontineParameterConstant.SOCIETY_SHARE_VERSION_V3;
    }

    @Override
    public BigDecimal processCollectionAllocation(
            TontineMember member,
            BigDecimal amountCollected,
            LocalDate allocationDate,
            boolean advanceToNextMonth,
            LocalDate contributionMonth) {
        throw new UnsupportedOperationException(
                "V3 utilise recalculateMemberFromCollections pour garantir la cohérence multi-mois.");
    }

    @Override
    public void recalculateMemberFromCollections(TontineMember member, List<TontineCollection> collections) {
        State state = new State(member, amountHelper);
        for (TontineCollection collection : TontineBalanceTopUp.regular(collections)) {
            state.applyCollection(collection);
        }
        state.applyToMember(member);
        TontineSocietyShareOverride.apply(member);
        TontineBalanceTopUp.apply(member, collections);
    }

    @Override
    public BigDecimal calculateTargetSocietyShare(TontineMember member, LocalDate upToDateInclusive) {
        return TontineMoney.of(member.getSocietyShare());
    }

    /** Nombre exact de mises dues pour un cumul brut donné dans un mois. */
    static int societyBlocks(BigDecimal grossAmount, BigDecimal dailyAmount) {
        if (!TontineMoney.isPositive(dailyAmount) || !TontineMoney.isPositive(grossAmount)) {
            return 0;
        }
        BigDecimal blockCost = TontineMoney.multiply(dailyAmount, DAYS_PER_BLOCK);
        BigDecimal[] divRem = grossAmount.divideAndRemainder(blockCost);
        int whole = divRem[0].intValueExact();
        return divRem[1].signum() > 0 ? whole + 1 : whole;
    }

    /** Compatibilité tests historiques. */
    static int societyBlocks(double grossAmount, double dailyAmount) {
        return societyBlocks(TontineMoney.of(grossAmount), TontineMoney.of(dailyAmount));
    }

    private static final class Bucket {
        private final BigDecimal dailyAmount;
        private BigDecimal gross = TontineMoney.ZERO;
        private BigDecimal societyPaid = TontineMoney.ZERO;

        private Bucket(BigDecimal dailyAmount) {
            this.dailyAmount = dailyAmount;
        }
    }

    private static final class State {
        private final TontineMember member;
        private final TontineAmountHistoryHelper helper;
        private final Map<YearMonth, Bucket> months = new TreeMap<>();
        private BigDecimal totalContribution = TontineMoney.ZERO;
        private BigDecimal totalSocietyShare = TontineMoney.ZERO;

        private State(TontineMember member, TontineAmountHistoryHelper helper) {
            this.member = member;
            this.helper = helper;
        }

        private void applyCollection(TontineCollection collection) {
            LocalDate allocationDate = collection.getCotisationDate() != null
                    ? collection.getCotisationDate()
                    : collection.getCollectionDate().toLocalDate();
            YearMonth baseMonth = collection.getContributionMonth() != null
                    ? YearMonth.from(collection.getContributionMonth())
                    : YearMonth.from(allocationDate);
            boolean advance = Boolean.TRUE.equals(collection.getAdvanceToNextMonth());
            BigDecimal amount = TontineMoney.of(collection.getAmount());

            BigDecimal societyShareAmount;
            YearMonth resolved = baseMonth;

            if (!advance) {
                societyShareAmount = applyToMonth(baseMonth, amount);
            } else {
                Bucket bucket = bucket(baseMonth);
                BigDecimal blockAmount = TontineMoney.multiply(bucket.dailyAmount, DAYS_PER_BLOCK);
                BigDecimal needed = TontineMoney.maxZero(TontineMoney.subtract(blockAmount, bucket.gross));
                if (bucket.gross.compareTo(blockAmount) >= 0) {
                    resolved = baseMonth.plusMonths(1);
                    societyShareAmount = applyToMonth(resolved, amount);
                } else if (amount.compareTo(needed) <= 0) {
                    int projectedDays = TontineMoney.isPositive(bucket.dailyAmount)
                            ? TontineMoney.add(bucket.gross, amount)
                                    .divide(bucket.dailyAmount, 0, RoundingMode.FLOOR)
                                    .intValue()
                            : 0;
                    if (projectedDays < DAYS_PER_BLOCK) {
                        throw new CustomValidationException(
                                "Impossible de passer au mois suivant : le mois courant n'atteint pas 31 jours de cotisation.");
                    }
                    societyShareAmount = applyToMonth(baseMonth, amount);
                } else {
                    BigDecimal onCurrent = applyToMonth(baseMonth, needed);
                    resolved = baseMonth.plusMonths(1);
                    societyShareAmount = TontineMoney.add(onCurrent, applyToMonth(resolved, TontineMoney.subtract(amount, needed)));
                }
            }

            collection.setSocietyShareAmount(societyShareAmount);
            collection.setContributionMonth(resolved.atDay(1));
            totalContribution = TontineMoney.add(totalContribution, amount);
        }

        private BigDecimal applyToMonth(YearMonth month, BigDecimal amount) {
            if (!TontineMoney.isPositive(amount)) {
                return TontineMoney.ZERO;
            }
            Bucket bucket = bucket(month);
            bucket.gross = TontineMoney.add(bucket.gross, amount);
            int blocks = societyBlocks(bucket.gross, bucket.dailyAmount);
            BigDecimal target = TontineMoney.multiply(bucket.dailyAmount, blocks);
            BigDecimal deficit = TontineMoney.maxZero(TontineMoney.subtract(target, bucket.societyPaid));
            BigDecimal paid = TontineMoney.min(amount, deficit);
            bucket.societyPaid = TontineMoney.add(bucket.societyPaid, paid);
            totalSocietyShare = TontineMoney.add(totalSocietyShare, paid);
            return paid;
        }

        private Bucket bucket(YearMonth month) {
            return months.computeIfAbsent(month,
                    m -> new Bucket(TontineMoney.of(helper.getDailyAmountForMonth(member, m))));
        }

        /** Paliers de 31 jours cotisés, tous mois confondus : un palier compte pour un mois, sans plafond. */
        private int completedBlocks() {
            BigDecimal days = months.values().stream()
                    .filter(bucket -> TontineMoney.isPositive(bucket.dailyAmount))
                    .map(bucket -> bucket.gross.divide(bucket.dailyAmount, 4, RoundingMode.DOWN))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            return days.divideToIntegralValue(BLOCK_DAYS).intValue();
        }

        private void applyToMember(TontineMember member) {
            BigDecimal available = TontineMoney.maxZero(TontineMoney.subtract(totalContribution, totalSocietyShare));
            member.setTotalContribution(totalContribution);
            member.setSocietyShare(totalSocietyShare);
            member.setAvailableContribution(available);
            member.setValidatedMonths(completedBlocks());
            member.setCurrentMonthDays(0);
        }
    }
}
