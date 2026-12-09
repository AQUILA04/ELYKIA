package com.optimize.elykia.tontine.domain;

import com.optimize.common.securities.service.ParameterService;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

class TontineBalanceTopUpTest {

    @Test
    void topUpIncreasesTheAvailableBalanceInFull() {
        V2TontineAllocationPolicy policy = new V2TontineAllocationPolicy(
                new TontineAmountHistoryHelper(mock(ParameterService.class)));
        TontineMember member = new TontineMember();
        member.setAmount(TontineMoney.of(100d));

        TontineCollection topUp = new TontineCollection();
        topUp.setAmount(TontineMoney.of(10_000d));
        topUp.setBalanceTopUp(true);
        topUp.setCollectionDate(LocalDateTime.of(2026, 12, 2, 10, 0));

        policy.recalculateMemberFromCollections(member, List.of(topUp));

        assertEquals(10_000d, TontineMoney.toDouble(member.getTotalContribution()));
        assertEquals(10_000d, TontineMoney.toDouble(member.getAvailableContribution()));
        assertEquals(0d, TontineMoney.toDouble(member.getSocietyShare()));
        assertEquals(0d, TontineMoney.toDouble(topUp.getSocietyShareAmount()));
    }
}
