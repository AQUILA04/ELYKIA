package com.optimize.elykia.core.service.sale;

import com.optimize.common.entities.enums.State;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.core.entity.sale.ClientReliquat;
import com.optimize.elykia.core.entity.sale.Credit;
import com.optimize.elykia.core.entity.sale.CreditTimeline;
import com.optimize.elykia.core.enumaration.CreditStatus;
import com.optimize.elykia.core.enumaration.OperationType;
import com.optimize.elykia.core.repository.ClientReliquatRepository;
import com.optimize.elykia.core.repository.CreditRepository;
import com.optimize.elykia.core.repository.CreditTimelineRepository;
import com.optimize.elykia.core.service.accounting.DailyAccountancyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CreditReliquatAutoSettlementServiceTest {

    private static final Long CLIENT_ID = 42L;

    @Mock private CreditRepository creditRepository;
    @Mock private CreditTimelineRepository creditTimelineRepository;
    @Mock private ClientReliquatRepository clientReliquatRepository;
    @Mock private ClientReliquatService clientReliquatService;
    @Mock private CreditService creditService;
    @Mock private DailyAccountancyService dailyAccountancyService;
    @Mock private ApplicationEventPublisher eventPublisher;
    @Mock private PlatformTransactionManager transactionManager;
    @Mock private TransactionStatus transactionStatus;

    private CreditReliquatAutoSettlementService service;
    private Client client;

    @BeforeEach
    void setUp() {
        lenient().when(transactionManager.getTransaction(any(TransactionDefinition.class))).thenReturn(transactionStatus);
        service = new CreditReliquatAutoSettlementService(
                creditRepository,
                creditTimelineRepository,
                clientReliquatRepository,
                clientReliquatService,
                creditService,
                dailyAccountancyService,
                eventPublisher,
                transactionManager);
        client = new Client();
        client.setId(CLIENT_ID);
        client.setFirstname("Elisabeth");
        client.setLastname("Ajondo");
        lenient().when(dailyAccountancyService.getByCollectorOrCreateNew(anyString()))
                .thenThrow(new RuntimeException("pas de caisse"));
        lenient().when(creditRepository.save(any(Credit.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(creditTimelineRepository.save(any(CreditTimeline.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(creditTimelineRepository.existsByReference(anyString())).thenReturn(false);
    }

    @Test
    void settleCoveredCreditsForClient_settlesWhenRemainingEqualsReliquat() {
        Credit credit = inProgress(1L, 225.0, LocalDate.of(2026, 7, 1));
        stubReliquat(225.0);
        when(creditRepository.findInProgressCreditSalesByClientId(CLIENT_ID)).thenReturn(List.of(credit));

        int settled = service.settleCoveredCreditsForClient(CLIENT_ID, true);

        assertEquals(1, settled);
        assertEquals(CreditStatus.SETTLED, credit.getStatus());
        assertEquals(0.0, credit.getTotalAmountRemaining());
        assertEquals(0, credit.getRemainingDaysCount());
        verify(clientReliquatService).consumeReliquat(eq(CLIENT_ID), eq(225.0), eq("REL-AUTO-1"), any());
        ArgumentCaptor<CreditTimeline> timeline = ArgumentCaptor.forClass(CreditTimeline.class);
        verify(creditTimelineRepository).save(timeline.capture());
        assertEquals(225.0, timeline.getValue().getAmount());
        assertEquals(225.0, timeline.getValue().getReliquatUsedAmount());
        verify(eventPublisher).publishEvent(any());
    }

    @Test
    void settleCoveredCreditsForClient_keepsExcessReliquat() {
        Credit credit = inProgress(2L, 225.0, LocalDate.of(2026, 7, 1));
        stubReliquat(400.0);
        when(creditRepository.findInProgressCreditSalesByClientId(CLIENT_ID)).thenReturn(List.of(credit));

        int settled = service.settleCoveredCreditsForClient(CLIENT_ID, false);

        assertEquals(1, settled);
        assertEquals(CreditStatus.SETTLED, credit.getStatus());
        verify(clientReliquatService).consumeReliquat(eq(CLIENT_ID), eq(225.0), eq("REL-AUTO-2"), any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void settleCoveredCreditsForClient_leavesPartialCoverageInProgress() {
        Credit credit = inProgress(3L, 500.0, LocalDate.of(2026, 7, 1));
        stubReliquat(100.0);
        when(creditRepository.findInProgressCreditSalesByClientId(CLIENT_ID)).thenReturn(List.of(credit));

        int settled = service.settleCoveredCreditsForClient(CLIENT_ID, true);

        assertEquals(0, settled);
        assertEquals(CreditStatus.INPROGRESS, credit.getStatus());
        assertEquals(500.0, credit.getTotalAmountRemaining());
        verify(clientReliquatService, never()).consumeReliquat(anyLong(), anyDouble(), anyString(), any());
        verify(creditTimelineRepository, never()).save(any());
    }

    @Test
    void settleCoveredCreditsForClient_settlesLaterCreditWhenEarlierIsOnlyPartiallyCovered() {
        Credit olderLarge = inProgress(10L, 500.0, LocalDate.of(2026, 6, 1));
        Credit newerSmall = inProgress(11L, 200.0, LocalDate.of(2026, 8, 1));
        stubReliquat(300.0);
        when(creditRepository.findInProgressCreditSalesByClientId(CLIENT_ID))
                .thenReturn(List.of(newerSmall, olderLarge));

        int settled = service.settleCoveredCreditsForClient(CLIENT_ID, true);

        assertEquals(1, settled);
        assertEquals(CreditStatus.INPROGRESS, olderLarge.getStatus());
        assertEquals(500.0, olderLarge.getTotalAmountRemaining());
        assertEquals(CreditStatus.SETTLED, newerSmall.getStatus());
        verify(clientReliquatService).consumeReliquat(eq(CLIENT_ID), eq(200.0), eq("REL-AUTO-11"), any());
        verify(clientReliquatService, never()).consumeReliquat(eq(CLIENT_ID), eq(500.0), anyString(), any());
    }

    @Test
    void settleCoveredCreditsForClient_isIdempotentWhenAutoReferenceAlreadyExists() {
        Credit credit = inProgress(4L, 225.0, LocalDate.of(2026, 7, 1));
        stubReliquat(225.0);
        when(creditRepository.findInProgressCreditSalesByClientId(CLIENT_ID)).thenReturn(List.of(credit));
        when(creditTimelineRepository.existsByReference("REL-AUTO-4")).thenReturn(true);

        int settled = service.settleCoveredCreditsForClient(CLIENT_ID, true);

        assertEquals(0, settled);
        assertEquals(CreditStatus.INPROGRESS, credit.getStatus());
        verify(clientReliquatService, never()).consumeReliquat(anyLong(), anyDouble(), anyString(), any());
    }

    @Test
    void catchUpCoveredCredits_isolatesEachClientAndContinuesAfterFailure() {
        when(creditRepository.findClientIdsWithInProgressCreditAndPositiveReliquat())
                .thenReturn(List.of(1L, 2L));
        when(transactionManager.getTransaction(any(TransactionDefinition.class))).thenReturn(transactionStatus);
        when(clientReliquatRepository.findByClientIdForUpdate(1L))
                .thenThrow(new RuntimeException("lock"));
        ClientReliquat reliquat = new ClientReliquat(client, 225.0);
        when(clientReliquatRepository.findByClientIdForUpdate(2L)).thenReturn(Optional.of(reliquat));
        Credit credit = inProgress(20L, 225.0, LocalDate.of(2026, 7, 1));
        when(creditRepository.findInProgressCreditSalesByClientId(2L)).thenReturn(List.of(credit));

        int settled = service.catchUpCoveredCredits();

        assertEquals(1, settled);
        assertEquals(CreditStatus.SETTLED, credit.getStatus());
        verify(transactionManager, atLeast(2)).getTransaction(any(TransactionDefinition.class));
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void creditOrder_isDeterministicByExpectedEndThenBeginThenId() {
        Credit later = inProgress(3L, 10.0, LocalDate.of(2026, 9, 1));
        later.setBeginDate(LocalDate.of(2026, 8, 1));
        Credit earlier = inProgress(2L, 10.0, LocalDate.of(2026, 7, 1));
        earlier.setBeginDate(LocalDate.of(2026, 6, 1));
        Credit sameEndLowerId = inProgress(1L, 10.0, LocalDate.of(2026, 7, 1));
        sameEndLowerId.setBeginDate(LocalDate.of(2026, 6, 1));

        List<Credit> credits = new java.util.ArrayList<>(List.of(later, earlier, sameEndLowerId));
        credits.sort(CreditReliquatAutoSettlementService.creditOrder());

        assertEquals(List.of(1L, 2L, 3L), credits.stream().map(Credit::getId).toList());
        assertTrue(CreditReliquatAutoSettlementService.autoSettleReference(9L).equals("REL-AUTO-9"));
    }

    private void stubReliquat(double amount) {
        when(clientReliquatRepository.findByClientIdForUpdate(CLIENT_ID))
                .thenReturn(Optional.of(new ClientReliquat(client, amount)));
    }

    private Credit inProgress(Long id, double remaining, LocalDate expectedEnd) {
        Credit credit = new Credit();
        credit.setId(id);
        credit.setClient(client);
        credit.setReference("DIST-" + id);
        credit.setCollector("COM009");
        credit.setType(OperationType.CREDIT);
        credit.setStatus(CreditStatus.INPROGRESS);
        credit.setState(State.ENABLED);
        credit.setTotalAmount(remaining + 1000.0);
        credit.setTotalAmountPaid(1000.0);
        credit.setTotalAmountRemaining(remaining);
        credit.setDailyStake(100.0);
        credit.setRemainingDaysCount(3);
        credit.setBeginDate(expectedEnd.minusDays(30));
        credit.setExpectedEndDate(expectedEnd);
        return credit;
    }
}
