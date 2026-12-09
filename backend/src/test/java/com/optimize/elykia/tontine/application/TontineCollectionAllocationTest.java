package com.optimize.elykia.tontine.application;

import com.optimize.elykia.tontine.domain.TontineMoney;

import com.optimize.common.securities.service.ParameterService;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineMemberAmountHistory;
import com.optimize.elykia.tontine.domain.TontineSession;
import com.optimize.elykia.tontine.domain.TontineSessionStatus;
import com.optimize.elykia.tontine.domain.TontineAmountHistoryHelper;
import com.optimize.elykia.tontine.domain.V1TontineAllocationPolicy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TontineCollectionAllocationTest {

    @Mock
    private ParameterService parameterService;

    private V1TontineAllocationPolicy policy;
    private int year;

    @BeforeEach
    void setUp() {
        TontineAmountHistoryHelper helper = new TontineAmountHistoryHelper(parameterService);
        policy = new V1TontineAllocationPolicy(helper);
        year = LocalDate.now().getYear();
        lenient().when(parameterService.isEnabled("USE_MEMBER_REGISTRATION_DATE_FOR_SHARE")).thenReturn(false);
    }

    @Test
    void calculateTargetSocietyShare_usesAllocationCutoff_notToday() {
        TontineMember member = buildMember(LocalDate.of(year, 1, 1), 1000.0);
        member.setSocietyShare(TontineMoney.of(1000.0));

        double targetThroughFebruary = TontineMoney.toDouble(policy.calculateTargetSocietyShare(member, LocalDate.of(year, 2, 28)));
        double targetThroughJune = TontineMoney.toDouble(policy.calculateTargetSocietyShare(member, LocalDate.of(year, 6, 30)));

        assertEquals(2000.0, targetThroughFebruary, 0.01);
        assertEquals(6000.0, targetThroughJune, 0.01);
    }

    @Test
    void recalculateMemberFromCollections_replaysFromSingleCollection() {
        TontineMember member = buildMember(LocalDate.of(year, 1, 1), 1000.0);

        var collection = new com.optimize.elykia.tontine.domain.TontineCollection();
        collection.setAmount(TontineMoney.of(31000.0));
        collection.setCollectionDate(LocalDate.of(year, 2, 28).atStartOfDay());
        collection.setState(com.optimize.common.entities.enums.State.ENABLED);
        collection.setTontineMember(member);

        policy.recalculateMemberFromCollections(member, java.util.List.of(collection));

        assertEquals(2000.0, TontineMoney.toDouble(member.getSocietyShare()), 0.01);
        assertEquals(31000.0, TontineMoney.toDouble(member.getTotalContribution()), 0.01);
        assertEquals(2000.0, TontineMoney.toDouble(collection.getSocietyShareAmount()), 0.01);
    }

    private TontineMember buildMember(LocalDate sessionStart, double dailyAmount) {
        TontineSession session = new TontineSession();
        session.setId(1L);
        session.setYear(sessionStart.getYear());
        session.setStartDate(sessionStart);
        session.setEndDate(LocalDate.of(sessionStart.getYear(), 11, 30));
        session.setStatus(TontineSessionStatus.ACTIVE);

        TontineMember member = new TontineMember();
        member.setTontineSession(session);
        member.setAmount(TontineMoney.of(dailyAmount));
        member.setSocietyShare(TontineMoney.of(0.0));
        member.setTotalContribution(TontineMoney.of(0.0));
        member.setAmountHistory(new ArrayList<>());
        member.setRegistrationDate(LocalDateTime.of(sessionStart, java.time.LocalTime.NOON));
        return member;
    }
}
