package com.optimize.elykia.core.service.stock;

import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.enumeration.ClientType;
import com.optimize.elykia.client.repository.ClientRepository;
import com.optimize.elykia.core.dto.PartialDeliveryResponseDTO;
import com.optimize.elykia.core.entity.article.Articles;
import com.optimize.elykia.core.entity.stock.StockTontineRequest;
import com.optimize.elykia.core.entity.stock.StockTontineRequestItem;
import com.optimize.elykia.core.entity.stock.StockTontineRequestItemSource;
import com.optimize.elykia.core.entity.tontine.TontineDelivery;
import com.optimize.elykia.core.entity.tontine.TontineDeliveryItem;
import com.optimize.elykia.core.entity.tontine.TontineMember;
import com.optimize.elykia.core.entity.tontine.TontineMemberAmountHistory;
import com.optimize.elykia.core.entity.tontine.TontineSession;
import com.optimize.elykia.core.enumaration.StockRequestStatus;
import com.optimize.elykia.core.enumaration.TontineMemberDeliveryStatus;
import com.optimize.elykia.core.enumaration.TontineMemberFrequency;
import com.optimize.elykia.core.enumaration.TontineSessionStatus;
import com.optimize.elykia.core.repository.ArticlesRepository;
import com.optimize.elykia.core.repository.StockTontineRequestRepository;
import com.optimize.elykia.core.repository.TontineDeliveryRepository;
import com.optimize.elykia.core.repository.TontineMemberRepository;
import com.optimize.elykia.core.repository.TontineSessionRepository;
import com.optimize.elykia.core.support.IntegrationTestSupport;
import com.optimize.elykia.core.util.TontineStockRequestSlices;
import jakarta.persistence.EntityManager;
import org.hibernate.Session;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/**
 * Livraison partielle d'une demande tontine dont la ligne cite plusieurs commandes.
 * L'index partiel {@code uk_stock_tontine_request_item_source_active} (V053) n'est pas
 * créé par le schéma Hibernate des tests : on le pose ici, comme en production.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class StockTontineRequestPartialDeliverySourcesIntegrationTest extends IntegrationTestSupport {

    private static final int[] SOURCE_QUANTITIES = {6, 7, 1, 11, 5, 5, 2, 3};
    private static final int REQUESTED = 40;
    private static final String COLLECTOR = "COM-PARTIAL";
    private static final double UNIT_PRICE = 1_000d;
    private static final double PURCHASE_PRICE = 800d;

    @Autowired
    private StockTontineRequestService stockTontineRequestService;
    @Autowired
    private ArticlesRepository articlesRepository;
    @Autowired
    private StockTontineRequestRepository stockTontineRequestRepository;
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

    @MockBean
    private UserService userService;
    @MockBean
    private User currentUser;

    @BeforeEach
    void magasinier() {
        when(userService.getCurrentUser()).thenReturn(currentUser);
        when(currentUser.getUsername()).thenReturn("mag001");
    }

    @Test
    void partialDeliveryOfEightSourcesSucceedsAndKeepsOneActiveSourcePerOrderLine() {
        Articles article = persistArticle(23);
        TontineDelivery delivery = persistOrder(article, "ELY-P8S1-0001", "LIV-P8S1", 2091);
        StockTontineRequest request = persistValidatedRequest(article, delivery, "TRQ-P8S1");
        installActiveSourceIndex();
        entityManager.flush();
        entityManager.clear();

        PartialDeliveryResponseDTO response = stockTontineRequestService.deliver(request.getId());
        entityManager.flush();
        entityManager.clear();

        assertEquals(PartialDeliveryResponseDTO.DeliveryType.PARTIAL, response.getDeliveryType());
        assertEquals(1, response.getDeliveredItems().size());
        assertEquals(23, response.getDeliveredItems().get(0).getQuantity());
        assertNotNull(response.getPendingRequestId());

        Articles stock = articlesRepository.findById(article.getId()).orElseThrow();
        assertEquals(0, stock.getStockQuantity());

        StockTontineRequest delivered = stockTontineRequestRepository.findByIdWithItems(request.getId()).orElseThrow();
        assertEquals(StockRequestStatus.DELIVERED, delivered.getStatus());
        StockTontineRequestItem deliveredItem = delivered.getItems().iterator().next();
        assertEquals(23, deliveredItem.getQuantity());

        StockTontineRequest pending = stockTontineRequestRepository
                .findByIdWithItems(response.getPendingRequestId()).orElseThrow();
        assertEquals(StockRequestStatus.VALIDATED, pending.getStatus());
        StockTontineRequestItem pendingItem = pending.getItems().iterator().next();
        assertEquals(17, pendingItem.getQuantity());

        assertSourcesAccountForEveryOrderLine(delivery.getId(), deliveredItem.getId(), pendingItem.getId());
    }

    @Test
    void fullDeliveryOfEightSourcesKeepsEveryOrderLine() {
        Articles article = persistArticle(REQUESTED);
        TontineDelivery delivery = persistOrder(article, "ELY-F8S1-0001", "LIV-F8S1", 2092);
        StockTontineRequest request = persistValidatedRequest(article, delivery, "TRQ-F8S1");
        installActiveSourceIndex();
        entityManager.flush();
        entityManager.clear();

        PartialDeliveryResponseDTO response = stockTontineRequestService.deliver(request.getId());
        entityManager.flush();
        entityManager.clear();

        assertEquals(PartialDeliveryResponseDTO.DeliveryType.FULL, response.getDeliveryType());
        assertNull(response.getPendingRequestId());
        assertEquals(REQUESTED, response.getDeliveredItems().get(0).getQuantity());

        Articles stock = articlesRepository.findById(article.getId()).orElseThrow();
        assertEquals(0, stock.getStockQuantity());

        StockTontineRequest delivered = stockTontineRequestRepository.findByIdWithItems(request.getId()).orElseThrow();
        assertEquals(StockRequestStatus.DELIVERED, delivered.getStatus());
        StockTontineRequestItem deliveredItem = delivered.getItems().iterator().next();
        assertEquals(REQUESTED, deliveredItem.getQuantity());

        assertSourcesAccountForEveryOrderLine(delivery.getId(), deliveredItem.getId(), null);
    }

    private void assertSourcesAccountForEveryOrderLine(Long deliveryId, Long deliveredItemId, Long pendingItemId) {
        @SuppressWarnings("unchecked")
        List<Object[]> duplicates = entityManager.createNativeQuery("""
                SELECT request_item_id, delivery_item_id, COUNT(*)
                FROM stock_tontine_request_item_source
                WHERE visibility <> 'DELETED'
                GROUP BY request_item_id, delivery_item_id
                HAVING COUNT(*) > 1
                """).getResultList();
        assertEquals(List.of(), duplicates);

        List<StockTontineRequestItemSource> sources = entityManager.createQuery("""
                SELECT s FROM StockTontineRequestItemSource s
                JOIN FETCH s.deliveryItem di
                JOIN FETCH s.requestItem
                WHERE di.delivery.id = :deliveryId
                """, StockTontineRequestItemSource.class)
                .setParameter("deliveryId", deliveryId)
                .getResultList();

        Map<Long, Integer> accounted = new HashMap<>();
        Map<Long, Integer> onDelivered = new HashMap<>();
        Map<Long, Integer> onPending = new HashMap<>();
        for (StockTontineRequestItemSource source : sources) {
            int quantity = source.getQuantity() == null ? 0 : source.getQuantity();
            assertTrue(quantity > 0);
            Long deliveryItemId = source.getDeliveryItem().getId();
            accounted.merge(deliveryItemId, quantity, Integer::sum);
            Long requestItemId = source.getRequestItem().getId();
            if (requestItemId.equals(deliveredItemId)) {
                onDelivered.merge(deliveryItemId, quantity, Integer::sum);
            } else if (pendingItemId != null && requestItemId.equals(pendingItemId)) {
                onPending.merge(deliveryItemId, quantity, Integer::sum);
            } else {
                throw new AssertionError("source rattachée à une autre ligne de demande: " + requestItemId);
            }
        }

        List<TontineDeliveryItem> orderLines = entityManager.createQuery(
                "SELECT i FROM TontineDeliveryItem i WHERE i.delivery.id = :deliveryId",
                TontineDeliveryItem.class)
                .setParameter("deliveryId", deliveryId)
                .getResultList();
        assertEquals(SOURCE_QUANTITIES.length, orderLines.size());
        int deliveredUnits = 0;
        int pendingUnits = 0;
        for (TontineDeliveryItem line : orderLines) {
            assertEquals(line.getQuantity(), accounted.get(line.getId()),
                    "la ligne de commande " + line.getId() + " doit être entièrement reprise");
            deliveredUnits += onDelivered.getOrDefault(line.getId(), 0);
            pendingUnits += onPending.getOrDefault(line.getId(), 0);
        }
        assertEquals(pendingItemId == null ? REQUESTED : 23, deliveredUnits);
        assertEquals(pendingItemId == null ? 0 : 17, pendingUnits);
    }

    private void installActiveSourceIndex() {
        entityManager.unwrap(Session.class).doWork(connection -> {
            try (Statement statement = connection.createStatement()) {
                statement.execute("""
                        CREATE UNIQUE INDEX IF NOT EXISTS uk_stock_tontine_request_item_source_active
                        ON stock_tontine_request_item_source (request_item_id, delivery_item_id)
                        WHERE visibility <> 'DELETED'
                        """);
            }
        });
    }

    private Articles persistArticle(int stockQuantity) {
        Articles article = new Articles();
        article.setName("Riz sources");
        article.setType("PACK");
        article.setMarque("Elykia");
        article.setModel("SRC-40");
        article.setStockQuantity(stockQuantity);
        article.setReservedQuantity(0);
        article.setPurchasePrice(PURCHASE_PRICE);
        article.setSellingPrice(UNIT_PRICE);
        article.setCreditSalePrice(UNIT_PRICE);
        return articlesRepository.saveAndFlush(article);
    }

    private TontineDelivery persistOrder(Articles article, String authenticityCode, String reference, int sessionYear) {
        Client client = new Client();
        client.setFirstname("Awa");
        client.setLastname("Sources");
        client.setCode(reference);
        client.setPhone("90000001");
        client.setCollector(COLLECTOR);
        client.setTontineCollector(COLLECTOR);
        client.setClientType(ClientType.CLIENT);
        client = clientRepository.saveAndFlush(client);

        TontineSession session = new TontineSession();
        session.setYear(sessionYear);
        session.setStartDate(LocalDate.of(sessionYear, 1, 1));
        session.setEndDate(LocalDate.of(sessionYear, 12, 31));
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
        member.setDeliveryStatus(TontineMemberDeliveryStatus.SESSION_INPROGRESS);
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
        delivery.setCommercialUsername(COLLECTOR);
        delivery.setReference(reference);
        delivery.setAuthenticityCode(authenticityCode);
        delivery.setTotalAmount(REQUESTED * UNIT_PRICE);
        delivery.setRemainingBalance(0d);
        for (int quantity : SOURCE_QUANTITIES) {
            TontineDeliveryItem line = new TontineDeliveryItem();
            line.setArticles(article);
            line.setArticleName(article.getName());
            line.setQuantity(quantity);
            line.setUnitPrice(UNIT_PRICE);
            line.setTotalPrice(quantity * UNIT_PRICE);
            delivery.addItem(line);
        }
        return deliveryRepository.saveAndFlush(delivery);
    }

    private StockTontineRequest persistValidatedRequest(Articles article, TontineDelivery delivery, String reference) {
        TontineDelivery managed = deliveryRepository.findById(delivery.getId()).orElseThrow();
        List<TontineDeliveryItem> lines = new ArrayList<>(managed.getItems());
        lines.sort((left, right) -> Long.compare(left.getId(), right.getId()));

        TontineDelivery ordered = new TontineDelivery();
        ordered.setId(managed.getId());
        ordered.setItems(lines);
        StockTontineRequestItem item = TontineStockRequestSlices.toItem(
                TontineStockRequestSlices.aggregate(List.of(ordered)).get(0));
        item.setItemName(article.getCommercialName() + " " + article.getName());
        item.setPurchasePrice(PURCHASE_PRICE);
        assertEquals(REQUESTED, item.getQuantity());
        assertEquals(SOURCE_QUANTITIES.length, item.getSources().size());

        StockTontineRequest request = new StockTontineRequest();
        request.setReference(reference);
        request.setCollector(COLLECTOR);
        request.setRequestDate(LocalDate.now());
        request.setValidationDate(LocalDate.now());
        request.setStatus(StockRequestStatus.VALIDATED);
        request.addItem(item);
        request.setTotalSalePrice(TontineStockRequestSlices.saleAmount(item));
        request.setTotalPurchasePrice(PURCHASE_PRICE * REQUESTED);
        return stockTontineRequestRepository.saveAndFlush(request);
    }
}
