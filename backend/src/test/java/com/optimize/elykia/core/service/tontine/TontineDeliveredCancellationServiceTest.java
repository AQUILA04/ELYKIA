package com.optimize.elykia.core.service.tontine;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserAccount;
import com.optimize.common.securities.models.UserProfil;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.client.entity.Account;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.service.AccountService;
import com.optimize.elykia.client.service.ClientService;
import com.optimize.elykia.core.entity.article.Articles;
import com.optimize.elykia.core.entity.sale.Credit;
import com.optimize.elykia.core.entity.sale.CreditArticles;
import com.optimize.elykia.core.entity.sale.CreditTimeline;
import com.optimize.elykia.core.entity.stock.StockTontineRequestDeliveryLink;
import com.optimize.elykia.core.entity.stock.TontineStockMovement;
import com.optimize.elykia.core.entity.tontine.TontineDelivery;
import com.optimize.elykia.core.entity.tontine.TontineMember;
import com.optimize.elykia.core.entity.tontine.TontineSession;
import com.optimize.elykia.core.entity.tontine.TontineStock;
import com.optimize.elykia.core.enumaration.CreditStatus;
import com.optimize.elykia.core.enumaration.OperationType;
import com.optimize.elykia.core.enumaration.TontineDeliveryOrderStatus;
import com.optimize.elykia.core.enumaration.TontineMemberDeliveryStatus;
import com.optimize.elykia.core.enumaration.TontineSessionStatus;
import com.optimize.elykia.core.enumaration.TontineStockMovementType;
import com.optimize.elykia.core.event.CreditCollectionCancelledEvent;
import com.optimize.elykia.core.event.TontineDeliveryCancelledEvent;
import com.optimize.elykia.core.repository.CreditRepository;
import com.optimize.elykia.core.repository.CreditTimelineRepository;
import com.optimize.elykia.core.repository.DailyOperationLogRepository;
import com.optimize.elykia.core.repository.StockTontineRequestDeliveryLinkRepository;
import com.optimize.elykia.core.repository.TontineCollectionRepository;
import com.optimize.elykia.core.repository.TontineDeliveryRepository;
import com.optimize.elykia.core.repository.TontineMemberRepository;
import com.optimize.elykia.core.repository.TontineSessionRepository;
import com.optimize.elykia.core.repository.TontineStockMovementRepository;
import com.optimize.elykia.core.repository.TontineStockRepository;
import com.optimize.elykia.core.service.stock.TontineStockMovementService;
import com.optimize.elykia.core.service.util.ClientAccountService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEvent;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TontineDeliveredCancellationServiceTest {

    @Mock private TontineDeliveryRepository deliveryRepository;
    @Mock private TontineMemberRepository memberRepository;
    @Mock private TontineSessionRepository sessionRepository;
    @Mock private TontineCollectionRepository collectionRepository;
    @Mock private TontineStockMovementRepository stockMovementRepository;
    @Mock private TontineStockRepository stockRepository;
    @Mock private TontineStockMovementService stockMovementService;
    @Mock private CreditRepository creditRepository;
    @Mock private CreditTimelineRepository creditTimelineRepository;
    @Mock private StockTontineRequestDeliveryLinkRepository deliveryLinkRepository;
    @Mock private AccountService accountService;
    @Mock private ClientAccountService clientAccountService;
    @Mock private ClientService clientService;
    @Mock private UserService userService;
    @Mock private ApplicationEventPublisher eventPublisher;
    @Mock private DailyOperationLogRepository operationLogRepository;

    private TontineDeliveredCancellationService service;

    @BeforeEach
    void setUp() {
        service = new TontineDeliveredCancellationService(
                deliveryRepository, memberRepository, sessionRepository, collectionRepository,
                stockMovementRepository, stockRepository, stockMovementService, creditRepository,
                creditTimelineRepository, deliveryLinkRepository, accountService, clientAccountService,
                clientService, userService, eventPublisher, operationLogRepository);
        lenient().when(operationLogRepository.countEnabledContaining(eq(OperationType.CREDIT_COLLECTION), anyString()))
                .thenReturn(1L);
        lenient().when(operationLogRepository.countEnabledContaining(
                        eq(OperationType.CREDIT_COLLECTION_CANCEL), anyString()))
                .thenReturn(0L);
    }

    @Test
    void cancelDelivered_reversesSaleStockAccountAndMarksTheDelivery() {
        when(userService.getCurrentUser()).thenReturn(user("ADMIN"));
        Fixture fixture = deliveredFixture(TontineSessionStatus.CLOSED, 8000.0, 1500.0);
        lockFixture(fixture, 10L);
        when(deliveryRepository.findById(10L)).thenReturn(Optional.of(fixture.delivery));
        when(stockMovementRepository.findByTontineDeliveryIdAndMovementTypeOrderByIdAsc(
                10L, TontineStockMovementType.TONTINE_DELIVERY)).thenReturn(List.of(fixture.movement));
        when(creditRepository.findById(77L)).thenReturn(Optional.of(fixture.sale));
        when(creditTimelineRepository.findByCreditIdAndState(77L, State.ENABLED)).thenReturn(List.of(fixture.timeline));
        when(stockRepository.findById(3L)).thenReturn(Optional.of(fixture.stock));
        when(stockRepository.save(fixture.stock)).thenReturn(fixture.stock);
        when(deliveryLinkRepository.findByDeliveryId(10L)).thenReturn(List.of(fixture.link));
        when(creditRepository.hasCreditInProgressForPurpose(anyLong(), any())).thenReturn(false);

        TontineDelivery result = service.cancel(10L, " Mauvais panier ");

        assertEquals(TontineDeliveryOrderStatus.CANCELLED, result.getOrderStatus());
        assertEquals("admin", result.getCancelledBy());
        assertEquals("Mauvais panier", result.getCancellationNote());
        assertEquals(CreditStatus.CANCELLED, fixture.sale.getStatus());
        assertEquals(State.DELETED, fixture.sale.getState());
        assertEquals(State.DELETED, fixture.timeline.getState());
        assertEquals(2, fixture.stock.getAvailableQuantity());
        assertEquals(0, fixture.stock.getDistributedQuantity());
        assertEquals(6500.0, fixture.account.getAccountBalance());
        assertEquals(TontineMemberDeliveryStatus.PENDING, fixture.member.getDeliveryStatus());
        assertEquals(TontineSessionStatus.CLOSED, fixture.session.getStatus());
        assertEquals(State.DELETED, fixture.link.getState());

        verify(stockMovementService).record(
                eq(3L), eq(77L), eq("T-1"), eq(null), eq(null), eq(null), eq(10L), eq("LIV-1"),
                eq("COM1"), eq(9L), eq("Riz"), eq(TontineStockMovementType.TONTINE_DELIVERY_CANCEL),
                eq(0), eq(2), eq(2));
        verify(clientAccountService).recordUnlinkedMovement(
                fixture.client, -1500.0, "TONTINE_DELIVERY_DEPOSIT_REVERSAL LIV-1");
        verify(clientAccountService, never()).recordMovement(any(), anyDouble(), anyString(), any());
        verify(collectionRepository).detachFromDelivery(10L);
        verify(clientService).updateTontineStatus(1L, Boolean.TRUE);
        verify(sessionRepository, never()).save(any());

        ArgumentCaptor<ApplicationEvent> events = ArgumentCaptor.forClass(ApplicationEvent.class);
        verify(eventPublisher, times(2)).publishEvent(events.capture());
        assertTrue(events.getAllValues().get(0) instanceof CreditCollectionCancelledEvent);
        CreditCollectionCancelledEvent collection = (CreditCollectionCancelledEvent) events.getAllValues().get(0);
        assertEquals(5000.0, collection.getAmount());
        assertEquals(LocalDate.of(2026, 12, 10), collection.getOperationDate());
        assertTrue(events.getAllValues().get(1) instanceof TontineDeliveryCancelledEvent);
        TontineDeliveryCancelledEvent deliveryEvent = (TontineDeliveryCancelledEvent) events.getAllValues().get(1);
        assertEquals(5000.0, deliveryEvent.getAmount());
        assertEquals("COM1", deliveryEvent.getCollector());
        assertEquals(LocalDate.of(2026, 12, 10), deliveryEvent.getOperationDate());
        assertEquals("Mauvais panier", deliveryEvent.getReason());
    }

    @Test
    void cancelDelivered_doesNotReverseARecoveryTheHandoverNoLongerAdds() {
        when(userService.getCurrentUser()).thenReturn(user("ADMIN"));
        when(operationLogRepository.countEnabledContaining(eq(OperationType.CREDIT_COLLECTION), anyString()))
                .thenReturn(0L);
        Fixture fixture = deliveredFixture(TontineSessionStatus.CLOSED, 8000.0, 0.0);
        lockFixture(fixture, 10L);
        when(deliveryRepository.findById(10L)).thenReturn(Optional.of(fixture.delivery));
        when(stockMovementRepository.findByTontineDeliveryIdAndMovementTypeOrderByIdAsc(
                10L, TontineStockMovementType.TONTINE_DELIVERY)).thenReturn(List.of(fixture.movement));
        when(creditRepository.findById(77L)).thenReturn(Optional.of(fixture.sale));
        when(creditTimelineRepository.findByCreditIdAndState(77L, State.ENABLED)).thenReturn(List.of(fixture.timeline));
        when(stockRepository.findById(3L)).thenReturn(Optional.of(fixture.stock));
        when(stockRepository.save(fixture.stock)).thenReturn(fixture.stock);
        when(deliveryLinkRepository.findByDeliveryId(10L)).thenReturn(List.of());
        when(creditRepository.hasCreditInProgressForPurpose(anyLong(), any())).thenReturn(false);

        service.cancel(10L, "Mauvais panier");

        ArgumentCaptor<ApplicationEvent> events = ArgumentCaptor.forClass(ApplicationEvent.class);
        verify(eventPublisher, times(1)).publishEvent(events.capture());
        assertTrue(events.getValue() instanceof TontineDeliveryCancelledEvent);
        assertEquals(State.DELETED, fixture.timeline.getState());
        assertEquals(CreditStatus.CANCELLED, fixture.sale.getStatus());
    }

    @Test
    void cancelDelivered_doesNotReverseARecoveryAlreadyReversed() {
        when(userService.getCurrentUser()).thenReturn(user("ADMIN"));
        when(operationLogRepository.countEnabledContaining(eq(OperationType.CREDIT_COLLECTION), anyString()))
                .thenReturn(1L);
        when(operationLogRepository.countEnabledContaining(eq(OperationType.CREDIT_COLLECTION_CANCEL), anyString()))
                .thenReturn(1L);
        Fixture fixture = deliveredFixture(TontineSessionStatus.CLOSED, 8000.0, 0.0);
        lockFixture(fixture, 10L);
        when(deliveryRepository.findById(10L)).thenReturn(Optional.of(fixture.delivery));
        when(stockMovementRepository.findByTontineDeliveryIdAndMovementTypeOrderByIdAsc(
                10L, TontineStockMovementType.TONTINE_DELIVERY)).thenReturn(List.of(fixture.movement));
        when(creditRepository.findById(77L)).thenReturn(Optional.of(fixture.sale));
        when(creditTimelineRepository.findByCreditIdAndState(77L, State.ENABLED)).thenReturn(List.of(fixture.timeline));
        when(stockRepository.findById(3L)).thenReturn(Optional.of(fixture.stock));
        when(stockRepository.save(fixture.stock)).thenReturn(fixture.stock);
        when(deliveryLinkRepository.findByDeliveryId(10L)).thenReturn(List.of());
        when(creditRepository.hasCreditInProgressForPurpose(anyLong(), any())).thenReturn(false);

        service.cancel(10L, "Déjà corrigé");

        ArgumentCaptor<ApplicationEvent> events = ArgumentCaptor.forClass(ApplicationEvent.class);
        verify(eventPublisher, times(1)).publishEvent(events.capture());
        assertTrue(events.getValue() instanceof TontineDeliveryCancelledEvent);
    }

    @Test
    void cancelDelivered_reopensAnEndedSessionSoANewHandoverIsPossible() {
        when(userService.getCurrentUser()).thenReturn(user("SUPER_ADMIN"));
        Fixture fixture = deliveredFixture(TontineSessionStatus.ENDED, 5000.0, 0.0);
        lockFixture(fixture, 10L);
        when(deliveryRepository.findById(10L)).thenReturn(Optional.of(fixture.delivery));
        when(stockMovementRepository.findByTontineDeliveryIdAndMovementTypeOrderByIdAsc(
                10L, TontineStockMovementType.TONTINE_DELIVERY)).thenReturn(List.of(fixture.movement));
        when(creditRepository.findById(77L)).thenReturn(Optional.of(fixture.sale));
        when(creditTimelineRepository.findByCreditIdAndState(77L, State.ENABLED)).thenReturn(List.of());
        when(stockRepository.findById(3L)).thenReturn(Optional.of(fixture.stock));
        when(stockRepository.save(fixture.stock)).thenReturn(fixture.stock);
        when(deliveryLinkRepository.findByDeliveryId(10L)).thenReturn(List.of());

        service.cancel(10L, "Erreur de membre");

        assertEquals(TontineSessionStatus.CLOSED, fixture.session.getStatus());
        verify(sessionRepository).save(fixture.session);
        assertEquals(TontineMemberDeliveryStatus.PENDING, fixture.member.getDeliveryStatus());
        verify(clientAccountService, never()).recordUnlinkedMovement(any(), anyDouble(), anyString());
    }

    @Test
    void cancelDelivered_refusesWhenTheRemainderWasAlreadySpent() {
        when(userService.getCurrentUser()).thenReturn(user("ADMIN"));
        Fixture fixture = deliveredFixture(TontineSessionStatus.CLOSED, 100.0, 1500.0);
        lockFixture(fixture, 10L);
        when(deliveryRepository.findById(10L)).thenReturn(Optional.of(fixture.delivery));
        when(stockMovementRepository.findByTontineDeliveryIdAndMovementTypeOrderByIdAsc(
                10L, TontineStockMovementType.TONTINE_DELIVERY)).thenReturn(List.of(fixture.movement));
        when(creditRepository.findById(77L)).thenReturn(Optional.of(fixture.sale));

        CustomValidationException error = assertThrows(CustomValidationException.class,
                () -> service.cancel(10L, "Erreur"));

        assertTrue(error.getMessage().contains("reliquat"));
        verify(creditRepository, never()).save(any());
        verify(deliveryRepository, never()).save(any());
    }

    @Test
    void cancelDelivered_refusesASecondTimeAndAnOrderNotYetHandedOver() {
        when(userService.getCurrentUser()).thenReturn(user("ADMIN"));
        Fixture cancelled = deliveredFixture(TontineSessionStatus.CLOSED, 8000.0, 0.0);
        cancelled.delivery.setOrderStatus(TontineDeliveryOrderStatus.CANCELLED);
        lockFixture(cancelled, 10L);
        when(deliveryRepository.findById(10L)).thenReturn(Optional.of(cancelled.delivery));
        assertTrue(assertThrows(CustomValidationException.class, () -> service.cancel(10L, "Encore"))
                .getMessage().contains("déjà annulée"));

        Fixture pending = deliveredFixture(TontineSessionStatus.CLOSED, 8000.0, 0.0);
        pending.member.setDeliveryStatus(TontineMemberDeliveryStatus.VALIDATED);
        pending.delivery.setId(11L);
        lockFixture(pending, 11L);
        when(deliveryRepository.findById(11L)).thenReturn(Optional.of(pending.delivery));
        assertTrue(assertThrows(CustomValidationException.class, () -> service.cancel(11L, "Trop tôt"))
                .getMessage().contains("pas encore été remise"));
    }

    @Test
    void cancelDelivered_isReservedToAdministrators() {
        when(userService.getCurrentUser()).thenReturn(user("GESTIONNAIRE"));
        assertTrue(assertThrows(CustomValidationException.class, () -> service.cancel(10L, "Motif"))
                .getMessage().contains("droit"));
        verify(deliveryRepository, never()).findById(any());
        verify(deliveryRepository, never()).findMemberIdById(any());
        verify(memberRepository, never()).lockById(any());
    }

    @Test
    void cancelDelivered_stopsWhenTheSaleCannotBeFound() {
        when(userService.getCurrentUser()).thenReturn(user("ADMIN"));
        Fixture fixture = deliveredFixture(TontineSessionStatus.CLOSED, 8000.0, 0.0);
        lockFixture(fixture, 10L);
        when(deliveryRepository.findById(10L)).thenReturn(Optional.of(fixture.delivery));
        when(stockMovementRepository.findByTontineDeliveryIdAndMovementTypeOrderByIdAsc(
                10L, TontineStockMovementType.TONTINE_DELIVERY)).thenReturn(List.of());
        when(creditRepository.findByClient_IdAndTypeOrderByBeginDateDesc(1L, OperationType.TONTINE))
                .thenReturn(List.of());

        assertTrue(assertThrows(CustomValidationException.class, () -> service.cancel(10L, "Introuvable"))
                .getMessage().contains("introuvable"));
        verify(stockRepository, never()).save(any());
    }

    @Test
    void cancelDelivered_withMovementsRestocksTheStockRowActuallyDeducted() {
        when(userService.getCurrentUser()).thenReturn(user("ADMIN"));
        Fixture fixture = deliveredFixture(TontineSessionStatus.CLOSED, 8000.0, 0.0);
        fixture.client.setCollector("COM009");
        fixture.client.setTontineCollector("COM011");
        fixture.delivery.setCommercialUsername("COM011");
        fixture.sale.setCollector("COM009");
        fixture.timeline.setCollector("COM009");
        fixture.stock.setCommercial("COM011");
        fixture.movement.setCollector("COM011");
        lockFixture(fixture, 10L);
        when(deliveryRepository.findById(10L)).thenReturn(Optional.of(fixture.delivery));
        when(stockMovementRepository.findByTontineDeliveryIdAndMovementTypeOrderByIdAsc(
                10L, TontineStockMovementType.TONTINE_DELIVERY)).thenReturn(List.of(fixture.movement));
        when(creditRepository.findById(77L)).thenReturn(Optional.of(fixture.sale));
        when(creditTimelineRepository.findByCreditIdAndState(77L, State.ENABLED)).thenReturn(List.of(fixture.timeline));
        when(stockRepository.findById(3L)).thenReturn(Optional.of(fixture.stock));
        when(stockRepository.save(fixture.stock)).thenReturn(fixture.stock);
        when(deliveryLinkRepository.findByDeliveryId(10L)).thenReturn(List.of());
        when(creditRepository.hasCreditInProgressForPurpose(anyLong(), any())).thenReturn(false);

        service.cancel(10L, "Stock tontine");

        assertEquals(2, fixture.stock.getAvailableQuantity());
        verify(stockRepository).findById(3L);
        verify(stockRepository, never()).findByArticleIdAndCommercialAndYear(any(), any(), any());
        verify(stockMovementService).record(
                eq(3L), eq(77L), eq("T-1"), eq(null), eq(null), eq(null), eq(10L), eq("LIV-1"),
                eq("COM011"), eq(9L), eq("Riz"), eq(TontineStockMovementType.TONTINE_DELIVERY_CANCEL),
                eq(0), eq(2), eq(2));
    }

    @Test
    void cancelDelivered_withoutMovementsRestocksTheTontineCommercialNotTheCreditCollector() {
        when(userService.getCurrentUser()).thenReturn(user("ADMIN"));
        Fixture fixture = deliveredFixture(TontineSessionStatus.CLOSED, 8000.0, 0.0);
        fixture.client.setCollector("COM009");
        fixture.client.setTontineCollector("COM011");
        fixture.delivery.setCommercialUsername("COM011");
        fixture.sale.setCollector("COM009");
        fixture.timeline.setCollector("COM009");
        fixture.stock.setCommercial("COM011");

        Articles article = new Articles();
        article.setId(9L);
        CreditArticles line = new CreditArticles();
        line.setArticles(article);
        line.setQuantity(2);
        fixture.sale.setArticles(Set.of(line));

        lockFixture(fixture, 10L);
        when(deliveryRepository.findById(10L)).thenReturn(Optional.of(fixture.delivery));
        when(stockMovementRepository.findByTontineDeliveryIdAndMovementTypeOrderByIdAsc(
                10L, TontineStockMovementType.TONTINE_DELIVERY)).thenReturn(List.of());
        when(creditRepository.findByClient_IdAndTypeOrderByBeginDateDesc(1L, OperationType.TONTINE))
                .thenReturn(List.of(fixture.sale));
        when(creditTimelineRepository.findByCreditIdAndState(77L, State.ENABLED)).thenReturn(List.of(fixture.timeline));
        when(stockRepository.findByArticleIdAndCommercialAndYear(9L, "COM011", 2026))
                .thenReturn(Optional.of(fixture.stock));
        when(stockRepository.save(fixture.stock)).thenReturn(fixture.stock);
        when(deliveryLinkRepository.findByDeliveryId(10L)).thenReturn(List.of());
        when(creditRepository.hasCreditInProgressForPurpose(anyLong(), any())).thenReturn(false);

        service.cancel(10L, "Stock du mauvais commercial");

        assertEquals(2, fixture.stock.getAvailableQuantity());
        verify(stockRepository).findByArticleIdAndCommercialAndYear(9L, "COM011", 2026);
        verify(stockRepository, never()).findByArticleIdAndCommercialAndYear(9L, "COM009", 2026);
        verify(stockMovementService).record(
                eq(3L), eq(77L), eq("T-1"), eq(null), eq(null), eq(null), eq(10L), eq("LIV-1"),
                eq("COM011"), eq(9L), eq("Riz"), eq(TontineStockMovementType.TONTINE_DELIVERY_CANCEL),
                eq(0), eq(2), eq(2));
    }

    @Test
    void cancelDelivered_cancelsEverySaleTiedToTheDeliveryMovements() {
        when(userService.getCurrentUser()).thenReturn(user("ADMIN"));
        Fixture fixture = deliveredFixture(TontineSessionStatus.CLOSED, 8000.0, 0.0);
        lockFixture(fixture, 10L);
        when(deliveryRepository.findById(10L)).thenReturn(Optional.of(fixture.delivery));

        Credit duplicate = new Credit();
        duplicate.setId(78L);
        duplicate.setType(OperationType.TONTINE);
        duplicate.setStatus(CreditStatus.SETTLED);
        duplicate.setState(State.ENABLED);
        duplicate.setTotalAmount(5000.0);
        duplicate.setReference("T-2");
        duplicate.setCollector("COM1");
        duplicate.setClient(fixture.client);
        duplicate.setBeginDate(LocalDate.of(2026, 12, 10));

        TontineStockMovement second = new TontineStockMovement();
        second.setId(6L);
        second.setTontineStockId(3L);
        second.setCreditId(78L);
        second.setCreditReference("T-2");
        second.setQuantityMoved(2);
        second.setCollector("COM1");
        second.setArticleId(9L);
        second.setMovementType(TontineStockMovementType.TONTINE_DELIVERY);

        when(stockMovementRepository.findByTontineDeliveryIdAndMovementTypeOrderByIdAsc(
                10L, TontineStockMovementType.TONTINE_DELIVERY)).thenReturn(List.of(fixture.movement, second));
        when(creditRepository.findById(77L)).thenReturn(Optional.of(fixture.sale));
        when(creditRepository.findById(78L)).thenReturn(Optional.of(duplicate));
        when(creditTimelineRepository.findByCreditIdAndState(77L, State.ENABLED)).thenReturn(List.of());
        when(creditTimelineRepository.findByCreditIdAndState(78L, State.ENABLED)).thenReturn(List.of());
        when(stockRepository.findById(3L)).thenReturn(Optional.of(fixture.stock));
        when(stockRepository.save(fixture.stock)).thenReturn(fixture.stock);
        when(deliveryLinkRepository.findByDeliveryId(10L)).thenReturn(List.of());
        when(creditRepository.hasCreditInProgressForPurpose(anyLong(), any())).thenReturn(false);

        service.cancel(10L, "Doublon de remise");

        assertEquals(CreditStatus.CANCELLED, fixture.sale.getStatus());
        assertEquals(State.DELETED, fixture.sale.getState());
        assertEquals(CreditStatus.CANCELLED, duplicate.getStatus());
        assertEquals(State.DELETED, duplicate.getState());
        assertEquals(4, fixture.stock.getAvailableQuantity());
        verify(stockMovementService, times(2)).record(
                eq(3L), any(), any(), eq(null), eq(null), eq(null), eq(10L), eq("LIV-1"),
                eq("COM1"), eq(9L), eq("Riz"), eq(TontineStockMovementType.TONTINE_DELIVERY_CANCEL),
                any(), eq(2), any());
    }

    private void lockFixture(Fixture fixture, long deliveryId) {
        when(deliveryRepository.findMemberIdById(deliveryId)).thenReturn(List.of(fixture.member.getId()));
        when(memberRepository.lockById(fixture.member.getId())).thenReturn(List.of(fixture.member.getId()));
        when(memberRepository.findById(fixture.member.getId())).thenReturn(Optional.of(fixture.member));
    }

    private static User user(String profile) {
        UserAccount account = new UserAccount();
        account.setUsername("admin");
        User user = new User("Admin", "Test", "M", "admin@elykia.local", "000", account);
        UserProfil profil = new UserProfil();
        profil.setName(profile);
        user.addProfile(profil);
        return user;
    }

    private static Fixture deliveredFixture(TontineSessionStatus sessionStatus, double accountBalance, double remainder) {
        Fixture fixture = new Fixture();
        fixture.account = new Account();
        fixture.account.setAccountBalance(accountBalance);
        fixture.client = new Client();
        fixture.client.setId(1L);
        fixture.client.setFirstname("Awa");
        fixture.client.setLastname("Koffi");
        fixture.client.setAccount(fixture.account);

        fixture.session = new TontineSession();
        fixture.session.setId(4L);
        fixture.session.setStatus(sessionStatus);

        fixture.member = new TontineMember();
        fixture.member.setId(8L);
        fixture.member.setClient(fixture.client);
        fixture.member.setTontineSession(fixture.session);
        fixture.member.setDeliveryStatus(TontineMemberDeliveryStatus.DELIVERED);

        fixture.delivery = new TontineDelivery();
        fixture.delivery.setId(10L);
        fixture.delivery.setTontineMember(fixture.member);
        fixture.delivery.setOrderStatus(TontineDeliveryOrderStatus.OPEN);
        fixture.delivery.setTotalAmount(5000.0);
        fixture.delivery.setRemainingBalance(remainder);
        fixture.delivery.setCommercialUsername("COM1");
        fixture.delivery.setReference("LIV-1");
        fixture.delivery.setDeliveryDate(LocalDateTime.of(2026, 12, 10, 15, 0));

        fixture.sale = new Credit();
        fixture.sale.setId(77L);
        fixture.sale.setType(OperationType.TONTINE);
        fixture.sale.setStatus(CreditStatus.SETTLED);
        fixture.sale.setState(State.ENABLED);
        fixture.sale.setTotalAmount(5000.0);
        fixture.sale.setReference("T-1");
        fixture.sale.setCollector("COM1");
        fixture.sale.setClient(fixture.client);
        fixture.sale.setBeginDate(LocalDate.of(2026, 12, 10));

        fixture.timeline = new CreditTimeline();
        fixture.timeline.setId(90L);
        fixture.timeline.setAmount(5000.0);
        fixture.timeline.setCollector("COM1");
        fixture.timeline.setReference("REC-1");
        fixture.timeline.setState(State.ENABLED);
        fixture.timeline.setAccountingDate(LocalDate.of(2026, 12, 10));

        fixture.stock = new TontineStock();
        fixture.stock.setId(3L);
        fixture.stock.setCommercial("COM1");
        fixture.stock.setArticleId(9L);
        fixture.stock.setArticleName("Riz");
        fixture.stock.setAvailableQuantity(0);
        fixture.stock.setDistributedQuantity(2);
        fixture.stock.setTotalQuantity(2);

        fixture.movement = new TontineStockMovement();
        fixture.movement.setId(5L);
        fixture.movement.setTontineStockId(3L);
        fixture.movement.setCreditId(77L);
        fixture.movement.setCreditReference("T-1");
        fixture.movement.setQuantityMoved(2);
        fixture.movement.setCollector("COM1");
        fixture.movement.setArticleId(9L);
        fixture.movement.setMovementType(TontineStockMovementType.TONTINE_DELIVERY);

        fixture.link = new StockTontineRequestDeliveryLink();
        fixture.link.setId(12L);
        fixture.link.setState(State.ENABLED);
        return fixture;
    }

    private static final class Fixture {
        Account account;
        Client client;
        TontineSession session;
        TontineMember member;
        TontineDelivery delivery;
        Credit sale;
        CreditTimeline timeline;
        TontineStock stock;
        TontineStockMovement movement;
        StockTontineRequestDeliveryLink link;
    }
}
