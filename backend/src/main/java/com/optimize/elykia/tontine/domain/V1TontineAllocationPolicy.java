package com.optimize.elykia.tontine.domain;

import com.optimize.common.entities.util.TontineParameterConstant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * @deprecated Remplacée par la politique unique {@link V3TontineAllocationPolicy} (décision q. 3).
 * Conservée pour la relecture des sessions historiques jusqu'au lot 8.
 */
@Deprecated(since = "2.35.0", forRemoval = true)
@Component
@RequiredArgsConstructor
public class V1TontineAllocationPolicy implements TontineAllocationPolicy {

    private static final int DAYS_PER_MONTH = 31;
    private static final int MAX_MONTHS = 10;

    private final TontineAmountHistoryHelper amountHelper;

    @Override
    public String version() {
        return TontineParameterConstant.SOCIETY_SHARE_VERSION_V1;
    }

    @Override
    public BigDecimal processCollectionAllocation(
            TontineMember member,
            BigDecimal amountCollectedExact,
            LocalDate allocationDate,
            boolean advanceToNextMonth,
            LocalDate contributionMonth) {
        // Politique dépréciée : calcul historique en double conservé tel quel, conversion aux bords.
        double amountCollected = TontineMoney.toDouble(amountCollectedExact);
        double currentSocietyShare = TontineMoney.toDouble(member.getSocietyShare());
        double currentTotalContribution = TontineMoney.toDouble(member.getTotalContribution());

        double targetSocietyShare = TontineMoney.toDouble(calculateTargetSocietyShare(member, allocationDate));
        double societyShareDeficit = Math.max(0.0, targetSocietyShare - currentSocietyShare);

        double amountForSociety = 0.0;
        if (societyShareDeficit > 0) {
            amountForSociety = Math.min(amountCollected, societyShareDeficit);
        }

        member.setSocietyShare(TontineMoney.of(currentSocietyShare + amountForSociety));
        member.setTotalContribution(TontineMoney.of(currentTotalContribution + amountCollected));
        calculateMemberStatus(member);
        return TontineMoney.of(amountForSociety);
    }

    @Override
    public void recalculateMemberFromCollections(TontineMember member, List<TontineCollection> collections) {
        member.setSocietyShare(TontineMoney.ZERO);
        member.setTotalContribution(TontineMoney.ZERO);
        member.setValidatedMonths(0);
        member.setCurrentMonthDays(0);
        member.setAvailableContribution(TontineMoney.ZERO);

        for (TontineCollection collection : TontineBalanceTopUp.regular(collections)) {
            LocalDate allocationDate = collection.getCollectionDate().toLocalDate();
            BigDecimal societyShareAmount = processCollectionAllocation(
                    member,
                    collection.getAmount(),
                    allocationDate,
                    false,
                    allocationDate.withDayOfMonth(1));
            collection.setSocietyShareAmount(societyShareAmount);
            if (collection.getContributionMonth() == null) {
                collection.setContributionMonth(allocationDate.withDayOfMonth(1));
            }
        }
        TontineSocietyShareOverride.apply(member);
        TontineBalanceTopUp.apply(member, collections);
    }

    @Override
    public BigDecimal calculateTargetSocietyShare(TontineMember member, LocalDate upToDateInclusive) {
        LocalDate startDate = amountHelper.getEffectiveMemberStartDate(member);
        double targetSocietyShare = 0.0;
        LocalDate iterDate = startDate;
        int monthsCounted = 0;

        while (!iterDate.isAfter(upToDateInclusive) && monthsCounted < MAX_MONTHS) {
            BigDecimal applicableAmount = amountHelper.getApplicableAmountForDate(member, iterDate, upToDateInclusive);
            targetSocietyShare += TontineMoney.toDouble(applicableAmount);
            monthsCounted++;
            iterDate = iterDate.plusMonths(1);
        }
        return TontineMoney.of(targetSocietyShare);
    }

    private void calculateMemberStatus(TontineMember member) {
        if (member.getAmount() == null || member.getAmount().signum() == 0) {
            return;
        }

        double dailyAmount = TontineMoney.toDouble(member.getAmount());
        double totalContrib = TontineMoney.toDouble(member.getTotalContribution());
        double societyShare = TontineMoney.toDouble(member.getSocietyShare());

        double availableContribution = Math.max(0.0, totalContrib - societyShare);
        int totalDaysAvailable = (int) (availableContribution / dailyAmount);
        int validatedMonths = totalDaysAvailable / DAYS_PER_MONTH;
        int remainderDays = totalDaysAvailable % DAYS_PER_MONTH;

        if (validatedMonths >= MAX_MONTHS) {
            validatedMonths = MAX_MONTHS;
            remainderDays = 0;
        }

        member.setValidatedMonths(validatedMonths);
        member.setCurrentMonthDays(remainderDays);
        member.setAvailableContribution(TontineMoney.of(availableContribution));
    }
}
