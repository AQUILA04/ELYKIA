package com.optimize.elykia.tontine.domain;


import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface TontineAllocationPolicy {

    String version();

    BigDecimal processCollectionAllocation(
            TontineMember member,
            BigDecimal amountCollected,
            LocalDate allocationDate,
            boolean advanceToNextMonth,
            LocalDate contributionMonth);

    void recalculateMemberFromCollections(TontineMember member, List<TontineCollection> collections);

    BigDecimal calculateTargetSocietyShare(TontineMember member, LocalDate upToDateInclusive);
}
