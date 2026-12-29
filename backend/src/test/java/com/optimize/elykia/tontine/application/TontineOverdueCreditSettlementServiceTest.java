package com.optimize.elykia.tontine.application;

import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.sale.api.CreditRecoveryUseCase;
import com.optimize.elykia.sale.api.OverdueCreditQueryPort;
import com.optimize.elykia.sale.api.OverdueCreditView;
import com.optimize.elykia.sale.api.RecordRecoveryCommand;
import com.optimize.elykia.sale.domain.CreditTimeline;
import com.optimize.elykia.sale.domain.RecoverySource;
import com.optimize.elykia.tontine.domain.TontineCreditSettlement;
import com.optimize.elykia.tontine.domain.TontineDelivery;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineMoney;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineCreditSettlementRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class TontineOverdueCreditSettlementServiceTest {

    private OverdueCreditQueryPort overdueCreditQueryPort;
    private CreditRecoveryUseCase creditRecoveryUseCase;
    private TontineCreditSettlementRepository settlementRepository;
    private TontineMemberRepository memberRepository;
    private TontineOverdueCreditSettlementService service;
    private final LocalDate today = LocalDate.of(2027, 12, 1);

    @BeforeEach
    void setUp() {
        overdueCreditQueryPort = mock(OverdueCreditQueryPort.class);
        creditRecoveryUseCase = mock(CreditRecoveryUseCase.class);
        settlementRepository = mock(TontineCreditSettlementRepository.class);
        memberRepository = mock(TontineMemberRepository.class);
        Clock clock = Clock.fixed(Instant.parse("2027-12-01T10:00:00Z"), ZoneOffset.UTC);
        service = new TontineOverdueCreditSettlementService(
                overdueCreditQueryPort, creditRecoveryUseCase, settlementRepository, memberRepository, clock);
    }

    @Test
    void recoverySourceTontineContribution_doesNotPublishCollectionEventImmediately() {
        assertFalse(RecoverySource.TONTINE_CONTRIBUTION.publishesCollectionEventImmediately());
        assertFalse(RecoverySource.TONTINE_CONTRIBUTION.publishesCommercialDailyReport(false));
    }

    @Test
    void noOverdueCredit_leavesFullContributionAvailable() {
        TontineMember member = member(1L, 100L, 10_000.0);
        TontineDelivery delivery = delivery(50L, member);
        when(overdueCreditQueryPort.findOverdueCreditsForClient(100L, today)).thenReturn(List.of());

        var outcome = service.settleOverdueCreditsAtDelivery(member, delivery, "ges001");

        assertEquals(0, BigDecimal.ZERO.compareTo(outcome.totalSettled()));
        assertEquals(0, TontineMoney.of(10_000.0).compareTo(outcome.remainingForDelivery()));
        assertFalse(outcome.fullyConsumedByOverdueCredit());
        verify(creditRecoveryUseCase, never()).recordRecoveryInCurrentTransaction(any());
    }

    @Test
    void contribution10000_overdue12000_allGoesToCreditAndZeroForGoods() {
        TontineMember member = member(1L, 100L, 10_000.0);
        TontineDelivery delivery = delivery(51L, member);
        when(overdueCreditQueryPort.findOverdueCreditsForClient(100L, today)).thenReturn(List.of(
                new OverdueCreditView(200L, "CRD-200", LocalDate.of(2027, 10, 15), TontineMoney.of(12_000.0))
        ));
        CreditTimeline tl = new CreditTimeline();
        tl.setId(900L);
        when(creditRecoveryUseCase.recordRecoveryInCurrentTransaction(any())).thenReturn(tl);

        var outcome = service.settleOverdueCreditsAtDelivery(member, delivery, "ges001");

        assertEquals(0, TontineMoney.of(10_000.0).compareTo(outcome.totalSettled()));
        assertEquals(0, BigDecimal.ZERO.compareTo(outcome.remainingForDelivery()));
        assertTrue(outcome.fullyConsumedByOverdueCredit());
        assertEquals(0, BigDecimal.ZERO.compareTo(member.getAvailableContribution()));

        ArgumentCaptor<RecordRecoveryCommand> cap = ArgumentCaptor.forClass(RecordRecoveryCommand.class);
        verify(creditRecoveryUseCase).recordRecoveryInCurrentTransaction(cap.capture());
        assertEquals(200L, cap.getValue().creditId());
        assertEquals(10_000.0, cap.getValue().amount());
        assertEquals(RecoverySource.TONTINE_CONTRIBUTION, cap.getValue().source());
        verify(settlementRepository).save(any(TontineCreditSettlement.class));
    }

    @Test
    void contribution10000_overdue3000_settles3000AndCapsDeliveryAt7000() {
        TontineMember member = member(2L, 101L, 10_000.0);
        TontineDelivery delivery = delivery(52L, member);
        when(overdueCreditQueryPort.findOverdueCreditsForClient(101L, today)).thenReturn(List.of(
                new OverdueCreditView(201L, "CRD-201", LocalDate.of(2027, 11, 1), TontineMoney.of(3_000.0))
        ));
        when(creditRecoveryUseCase.recordRecoveryInCurrentTransaction(any())).thenReturn(new CreditTimeline());

        var outcome = service.settleOverdueCreditsAtDelivery(member, delivery, "ges001");

        assertEquals(0, TontineMoney.of(3_000.0).compareTo(outcome.totalSettled()));
        assertEquals(0, TontineMoney.of(7_000.0).compareTo(outcome.remainingForDelivery()));
        assertFalse(outcome.fullyConsumedByOverdueCredit());
        assertEquals(0, TontineMoney.of(7_000.0).compareTo(member.getAvailableContribution()));
    }

    @Test
    void multipleOverdueCredits_settledOldestFirstAndIdempotentOnReplay() {
        TontineMember member = member(3L, 102L, 5_000.0);
        TontineDelivery delivery = delivery(53L, member);
        when(overdueCreditQueryPort.findOverdueCreditsForClient(102L, today)).thenReturn(List.of(
                new OverdueCreditView(301L, "CRD-OLD", LocalDate.of(2027, 9, 1), TontineMoney.of(3_000.0)),
                new OverdueCreditView(302L, "CRD-NEW", LocalDate.of(2027, 10, 1), TontineMoney.of(4_000.0))
        ));
        when(creditRecoveryUseCase.recordRecoveryInCurrentTransaction(any())).thenReturn(new CreditTimeline());

        var outcome = service.settleOverdueCreditsAtDelivery(member, delivery, "ges001");

        assertEquals(0, TontineMoney.of(5_000.0).compareTo(outcome.totalSettled()));
        assertTrue(outcome.fullyConsumedByOverdueCredit());

        ArgumentCaptor<RecordRecoveryCommand> cap = ArgumentCaptor.forClass(RecordRecoveryCommand.class);
        verify(creditRecoveryUseCase, times(2)).recordRecoveryInCurrentTransaction(cap.capture());
        assertEquals(301L, cap.getAllValues().get(0).creditId());
        assertEquals(3_000.0, cap.getAllValues().get(0).amount());
        assertEquals(302L, cap.getAllValues().get(1).creditId());
        assertEquals(2_000.0, cap.getAllValues().get(1).amount());
    }

    @Test
    void reverseSettlements_cancelsRecoveryAndRestoresMemberContribution() {
        TontineMember member = member(4L, 103L, 0.0);
        TontineCreditSettlement entry = new TontineCreditSettlement();
        entry.setId(77L);
        entry.setTontineMember(member);
        entry.setCreditId(401L);
        entry.setTontineDeliveryId(54L);
        entry.setAmount(TontineMoney.of(6_000.0));
        entry.setRecoveryTimelineId(999L);
        entry.setReversed(false);
        entry.setIdempotencyKey("TONTINE-CREDIT-SETTLE:4:54:401");

        when(settlementRepository.findByTontineDeliveryIdAndReversedFalseOrderByIdAsc(54L))
                .thenReturn(List.of(entry));

        BigDecimal restored = service.reverseSettlementsForDelivery(54L, "admin");

        assertEquals(0, TontineMoney.of(6_000.0).compareTo(restored));
        assertTrue(entry.isReversed());
        assertEquals("admin", entry.getReversedBy());
        assertEquals("TONTINE-CREDIT-SETTLE:4:54:401:REV:77", entry.getIdempotencyKey());
        assertEquals(0, TontineMoney.of(6_000.0).compareTo(member.getAvailableContribution()));
        verify(creditRecoveryUseCase).cancelRecovery(999L);
        verify(creditRecoveryUseCase).releaseCancelledRecoveryReference(999L);
        verify(creditRecoveryUseCase, never()).recordRecovery(any());
    }

    @Test
    void reverseSettlements_refusesAnImputationWithoutRecoveryTimeline() {
        TontineMember member = member(4L, 103L, 0.0);
        TontineCreditSettlement entry = new TontineCreditSettlement();
        entry.setId(78L);
        entry.setTontineMember(member);
        entry.setCreditId(401L);
        entry.setTontineDeliveryId(54L);
        entry.setAmount(TontineMoney.of(6_000.0));
        entry.setReversed(false);
        when(settlementRepository.findByTontineDeliveryIdAndReversedFalseOrderByIdAsc(54L))
                .thenReturn(List.of(entry));

        assertThrows(com.optimize.common.entities.exception.CustomValidationException.class,
                () -> service.reverseSettlementsForDelivery(54L, "admin"));
        verify(creditRecoveryUseCase, never()).cancelRecovery(any());
        assertEquals(0, TontineMoney.ZERO.compareTo(member.getAvailableContribution()));
    }

    @Test
    void reverseSettlements_secondCallRestoresNothing() {
        when(settlementRepository.findByTontineDeliveryIdAndReversedFalseOrderByIdAsc(54L))
                .thenReturn(List.of());

        BigDecimal restored = service.reverseSettlementsForDelivery(54L, "admin");

        assertEquals(0, TontineMoney.ZERO.compareTo(restored));
        verify(creditRecoveryUseCase, never()).cancelRecovery(any());
    }

    @Test
    void replayWithExistingSettlement_subtractsAlreadySettledAmountFromRemaining() {
        TontineMember member = member(6L, 105L, 10_000.0);
        TontineDelivery delivery = delivery(55L, member);
        when(overdueCreditQueryPort.findOverdueCreditsForClient(105L, today)).thenReturn(List.of(
                new OverdueCreditView(601L, "CRD-601", LocalDate.of(2027, 10, 1), TontineMoney.of(3_000.0))
        ));
        TontineCreditSettlement existing = new TontineCreditSettlement();
        existing.setAmount(TontineMoney.of(3_000.0));
        existing.setReversed(false);
        when(settlementRepository.findByIdempotencyKey("TONTINE-CREDIT-SETTLE:6:55:601"))
                .thenReturn(Optional.of(existing));

        var outcome = service.settleOverdueCreditsAtDelivery(member, delivery, "ges001");

        assertEquals(0, TontineMoney.of(3_000.0).compareTo(outcome.totalSettled()));
        assertEquals(0, TontineMoney.of(7_000.0).compareTo(outcome.remainingForDelivery()));
        verify(creditRecoveryUseCase, never()).recordRecoveryInCurrentTransaction(any());
        verify(settlementRepository, never()).save(any());
    }

    @Test
    void previewForMember_computesExpectedDeductionAndRemainingCeiling() {
        TontineMember member = member(5L, 104L, 10_000.0);
        when(memberRepository.findById(5L)).thenReturn(Optional.of(member));
        when(overdueCreditQueryPort.findOverdueCreditsForClient(104L, today)).thenReturn(List.of(
                new OverdueCreditView(501L, "CRD-501", LocalDate.of(2027, 10, 1), TontineMoney.of(3_000.0))
        ));

        var preview = service.previewForMember(5L);

        assertEquals(0, TontineMoney.of(3_000.0).compareTo(preview.amountToSettle()));
        assertEquals(0, TontineMoney.of(7_000.0).compareTo(preview.remainingForDelivery()));
        assertTrue(preview.canDeliverGoods());
    }

    @Test
    void previewForMember_hidesMemberOfAnotherAgency() {
        TontineMember member = member(5L, 104L, 10_000.0);
        member.getClient().setAgencyId(9L);
        when(memberRepository.findById(5L)).thenReturn(Optional.of(member));
        com.optimize.common.securities.security.agency.AgencyContext.setCurrentAgencyId(4L);
        try {
            assertThrows(com.optimize.common.entities.exception.ResourceNotFoundException.class,
                    () -> service.previewForMember(5L));
        } finally {
            com.optimize.common.securities.security.agency.AgencyContext.clear();
        }
    }

    private static TontineMember member(Long id, Long clientId, double available) {
        Client c = new Client();
        c.setId(clientId);
        c.setCollector("com001");
        TontineMember m = new TontineMember();
        m.setId(id);
        m.setClient(c);
        m.setAvailableContribution(TontineMoney.of(available));
        return m;
    }

    private static TontineDelivery delivery(Long id, TontineMember member) {
        TontineDelivery d = new TontineDelivery();
        d.setId(id);
        d.setTontineMember(member);
        return d;
    }
}
