package com.optimize.elykia.core.service.stock;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.core.entity.article.Articles;
import com.optimize.elykia.core.entity.stock.StockTontineRequest;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.enumeration.ClientType;
import com.optimize.elykia.client.repository.ClientRepository;
import com.optimize.elykia.core.entity.stock.StockTontineRequestDeliveryLink;
import com.optimize.elykia.core.entity.stock.StockTontineRequestItem;
import com.optimize.elykia.core.entity.tontine.TontineDelivery;
import com.optimize.elykia.core.entity.tontine.TontineMember;
import com.optimize.elykia.core.entity.tontine.TontineMemberAmountHistory;
import com.optimize.elykia.core.entity.tontine.TontineSession;
import com.optimize.elykia.core.enumaration.StockRequestStatus;
import com.optimize.elykia.core.enumaration.TontineMemberDeliveryStatus;
import com.optimize.elykia.core.enumaration.TontineMemberFrequency;
import com.optimize.elykia.core.enumaration.TontineSessionStatus;
import com.optimize.elykia.core.repository.ArticlesRepository;
import com.optimize.elykia.core.repository.StockTontineRequestDeliveryLinkRepository;
import com.optimize.elykia.core.repository.StockTontineRequestRepository;
import com.optimize.elykia.core.repository.TontineDeliveryRepository;
import com.optimize.elykia.core.repository.TontineMemberRepository;
import com.optimize.elykia.core.repository.TontineSessionRepository;
import com.optimize.elykia.core.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
class StockTontineRequestManualCreateIntegrationTest extends IntegrationTestSupport {

    @Autowired
    private StockTontineRequestManualCreateService manualCreateService;
    @Autowired
    private StockTontineRequestService stockTontineRequestService;
    @Autowired
    private ArticlesRepository articlesRepository;
    @Autowired
    private StockTontineRequestRepository stockTontineRequestRepository;
    @Autowired
    private StockTontineRequestDeliveryLinkRepository linkRepository;
    @Autowired
    private ClientRepository clientRepository;
    @Autowired
    private TontineSessionRepository sessionRepository;
    @Autowired
    private TontineMemberRepository memberRepository;
    @Autowired
    private TontineDeliveryRepository deliveryRepository;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private PlatformTransactionManager transactionManager;

    @MockBean
    private UserService userService;
    @MockBean
    private User currentUser;

    private Articles articleA;
    private Articles articleB;

    @BeforeEach
    void setUp() {
        when(userService.getCurrentUser()).thenReturn(currentUser);
        when(currentUser.getUsername()).thenReturn("COM011");
        articleA = persistArticle("RIZ-A-" + UUID.randomUUID());
        articleB = persistArticle("RIZ-B-" + UUID.randomUUID());
    }

    @Test
    void sameClientRequestIdReturnsTheExistingRequest() {
        String key = UUID.randomUUID().toString();
        StockTontineRequest first = manualCreateService.create(manualRequest("COM011", key, articleA, 3));
        StockTontineRequest second = manualCreateService.create(manualRequest("COM011", key, articleA, 3));

        assertEquals(first.getId(), second.getId());
        assertEquals(first.getReference(), second.getReference());
        assertEquals(1, stockTontineRequestRepository.findByCollector("COM011").stream()
                .filter(request -> key.equals(request.getClientRequestId()))
                .count());
        assertEquals(first.getId(), stockTontineRequestRepository.findByClientRequestIdWithItems(key).orElseThrow().getId());
    }

    @Test
    void omittedClientRequestIdStillCreatesARequest() {
        StockTontineRequest created = manualCreateService.create(manualRequest("COM-OLD", null, articleA, 2));
        assertNotNull(created.getId());
        assertNotNull(created.getReference());
        assertTrue(created.getReference().matches("TRQ-\\d{4}-\\d{2}-[0-9A-F]{8}"));
        assertEquals(created.getId().longValue(), Long.parseLong(created.getReference().substring(created.getReference().length() - 8), 16));
    }

    @Test
    void identicalManualRequestWithinFiveMinutesIsRejected() {
        StockTontineRequest first = manualCreateService.create(manualRequest("COM-DUP", null, articleA, 5));
        CustomValidationException exception = assertThrows(CustomValidationException.class,
                () -> manualCreateService.create(manualRequest("COM-DUP", null, articleA, 5)));
        assertTrue(exception.getMessage().contains(first.getReference()));
        assertEquals(1, stockTontineRequestRepository.findByCollector("COM-DUP").size());
    }

    @Test
    void differentQuantityIsAllowedWithinFiveMinutes() {
        manualCreateService.create(manualRequest("COM-QTY", null, articleA, 5));
        StockTontineRequest second = manualCreateService.create(manualRequest("COM-QTY", null, articleA, 6));
        assertNotNull(second.getId());
        assertEquals(2, stockTontineRequestRepository.findByCollector("COM-QTY").size());
    }

    @Test
    void cancelledAndRefusedRequestsDoNotBlockRecreation() {
        StockTontineRequest cancelled = manualCreateService.create(manualRequest("COM-CAN", null, articleA, 4));
        cancelled.setStatus(StockRequestStatus.CANCELLED);
        stockTontineRequestRepository.saveAndFlush(cancelled);

        StockTontineRequest refused = manualCreateService.create(manualRequest("COM-REF", null, articleB, 4));
        refused.setStatus(StockRequestStatus.REFUSED);
        stockTontineRequestRepository.saveAndFlush(refused);

        StockTontineRequest againCancelled = manualCreateService.create(manualRequest("COM-CAN", null, articleA, 4));
        StockTontineRequest againRefused = manualCreateService.create(manualRequest("COM-REF", null, articleB, 4));
        assertNotEquals(cancelled.getId(), againCancelled.getId());
        assertNotEquals(refused.getId(), againRefused.getId());
    }

    @Test
    void requestOlderThanFiveMinutesDoesNotBlock() {
        StockTontineRequest first = manualCreateService.create(manualRequest("COM-OLDWIN", null, articleA, 8));
        backdate(first.getId(), LocalDateTime.now().minusMinutes(6));

        StockTontineRequest second = manualCreateService.create(manualRequest("COM-OLDWIN", null, articleA, 8));
        assertNotEquals(first.getId(), second.getId());
    }

    @Test
    void genericSaveIsNotBlockedByTheManualDuplicateGuard() {
        StockTontineRequest first = stockTontineRequestService.save(manualRequest("COM-SAVE", null, articleA, 7));
        StockTontineRequest second = stockTontineRequestService.save(manualRequest("COM-SAVE", null, articleA, 7));
        assertNotEquals(first.getId(), second.getId());
        assertEquals(2, stockTontineRequestRepository.findByCollector("COM-SAVE").size());
    }

    @Test
    void linkedDeliveryRequestDoesNotBlockAManualRecreation() {
        StockTontineRequest linked = stockTontineRequestService.save(manualRequest("COM-LINK", null, articleA, 7));
        persistLink(linked, persistDelivery("COM-LINK"));

        StockTontineRequest manual = manualCreateService.create(manualRequest("COM-LINK", null, articleA, 7));
        assertNotEquals(linked.getId(), manual.getId());
    }

    @Test
    void concurrentCreatesWithTheSameClientRequestIdKeepASingleRow() throws Exception {
        String key = UUID.randomUUID().toString();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Long>> futures = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            futures.add(pool.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return manualCreateService.create(manualRequest("COM-RACE", key, articleA, 9)).getId();
            }));
        }
        start.countDown();
        Long firstId = futures.get(0).get(20, TimeUnit.SECONDS);
        Long secondId = futures.get(1).get(20, TimeUnit.SECONDS);
        pool.shutdownNow();

        assertEquals(firstId, secondId);
        assertEquals(1, stockTontineRequestRepository.findByCollector("COM-RACE").stream()
                .filter(request -> key.equals(request.getClientRequestId()))
                .count());
    }

    @Test
    void concurrentManualCreatesWithoutKeyRejectTheDuplicate() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Object>> futures = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            futures.add(pool.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                try {
                    return manualCreateService.create(manualRequest("COM-LOCK", null, articleB, 11));
                } catch (CustomValidationException ex) {
                    return ex;
                }
            }));
        }
        start.countDown();
        Object first = futures.get(0).get(20, TimeUnit.SECONDS);
        Object second = futures.get(1).get(20, TimeUnit.SECONDS);
        pool.shutdownNow();

        long successes = List.of(first, second).stream().filter(StockTontineRequest.class::isInstance).count();
        long refusals = List.of(first, second).stream().filter(CustomValidationException.class::isInstance).count();
        assertEquals(1, successes);
        assertEquals(1, refusals);
        assertEquals(1, stockTontineRequestRepository.findByCollector("COM-LOCK").size());
    }

    private StockTontineRequest manualRequest(String collector, String clientRequestId, Articles article, int quantity) {
        StockTontineRequest request = new StockTontineRequest();
        request.setCollector(collector);
        request.setClientRequestId(clientRequestId);
        StockTontineRequestItem item = new StockTontineRequestItem();
        Articles stub = new Articles();
        stub.setId(article.getId());
        item.setArticle(stub);
        item.setQuantity(quantity);
        request.addItem(item);
        return request;
    }

    private Articles persistArticle(String name) {
        Articles article = new Articles();
        article.setName(name);
        article.setType("PACK");
        article.setMarque("Elykia");
        article.setModel("M-DUP");
        article.setStockQuantity(50);
        article.setReservedQuantity(0);
        article.setPurchasePrice(800.0);
        article.setSellingPrice(1_500.0);
        article.setCreditSalePrice(1_800.0);
        return articlesRepository.saveAndFlush(article);
    }

    private TontineDelivery persistDelivery(String collector) {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Client client = new Client();
        client.setFirstname("Awa");
        client.setLastname("Link");
        client.setCode("C-" + suffix);
        client.setPhone("90000002");
        client.setCollector(collector);
        client.setTontineCollector(collector);
        client.setClientType(ClientType.CLIENT);
        client = clientRepository.saveAndFlush(client);

        TontineSession session = new TontineSession();
        session.setYear(2099);
        session.setStartDate(LocalDate.of(2099, 1, 1));
        session.setEndDate(LocalDate.of(2099, 12, 31));
        session.setStatus(TontineSessionStatus.ACTIVE);
        session.setTotalRevenue(0d);
        session = sessionRepository.saveAndFlush(session);

        TontineMember member = new TontineMember();
        member.setTontineSession(session);
        member.setClient(client);
        member.setRegistrationDate(LocalDateTime.of(session.getStartDate(), LocalTime.NOON));
        member.setFrequency(TontineMemberFrequency.DAILY);
        member.setAmount(1_000d);
        member.setTotalContribution(0d);
        member.setSocietyShare(0d);
        member.setAvailableContribution(0d);
        member.setValidatedMonths(0);
        member.setCurrentMonthDays(0);
        member.setDeliveryStatus(TontineMemberDeliveryStatus.PENDING);
        member.setCarnetVerified(false);
        TontineMemberAmountHistory history = new TontineMemberAmountHistory();
        history.setTontineMember(member);
        history.setAmount(1_000d);
        history.setStartDate(session.getStartDate());
        member.getAmountHistory().add(history);
        member = memberRepository.saveAndFlush(member);

        TontineDelivery delivery = new TontineDelivery();
        delivery.setTontineMember(member);
        delivery.setDeliveryDate(LocalDateTime.now());
        delivery.setRequestDate(LocalDateTime.now());
        delivery.setCommercialUsername(collector);
        delivery.setReference("LIV-" + suffix);
        delivery.setAuthenticityCode(("ELY-" + suffix + "0000").substring(0, 13));
        delivery.setTotalAmount(1_500d);
        delivery.setRemainingBalance(0d);
        return deliveryRepository.saveAndFlush(delivery);
    }

    private void persistLink(StockTontineRequest request, TontineDelivery delivery) {
        StockTontineRequestDeliveryLink link = new StockTontineRequestDeliveryLink();
        link.setStockTontineRequest(request);
        link.setDelivery(delivery);
        linkRepository.saveAndFlush(link);
    }

    private void backdate(Long id, LocalDateTime createdDate) {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.executeWithoutResult(status -> entityManager.createNativeQuery(
                        "UPDATE stock_tontine_request SET date_reg = :created WHERE id = :id")
                .setParameter("created", createdDate)
                .setParameter("id", id)
                .executeUpdate());
        entityManager.clear();
    }
}
