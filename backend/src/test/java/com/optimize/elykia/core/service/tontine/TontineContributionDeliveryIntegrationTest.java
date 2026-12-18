package com.optimize.elykia.core.service.tontine;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.util.TontineParameterConstant;
import com.optimize.common.securities.models.Parameter;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserPermission;
import com.optimize.common.securities.repository.ParameterRepository;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.enumeration.ClientType;
import com.optimize.elykia.client.repository.ClientRepository;
import com.optimize.elykia.core.dto.CreateDeliveryDto;
import com.optimize.elykia.core.dto.DeliveryItemDto;
import com.optimize.elykia.core.dto.TontineCollectionDto;
import com.optimize.elykia.core.entity.article.Articles;
import com.optimize.elykia.core.entity.sale.Credit;
import com.optimize.elykia.core.entity.sale.CreditArticles;
import com.optimize.elykia.core.entity.sale.CreditTimeline;
import com.optimize.elykia.core.entity.tontine.TontineCollection;
import com.optimize.elykia.core.entity.tontine.TontineDelivery;
import com.optimize.elykia.core.entity.tontine.TontineMember;
import com.optimize.elykia.core.entity.tontine.TontineMemberAmountHistory;
import com.optimize.elykia.core.entity.tontine.TontineSession;
import com.optimize.elykia.core.entity.stock.StockTontineRequest;
import com.optimize.elykia.core.entity.stock.StockTontineRequestDeliveryLink;
import com.optimize.elykia.core.entity.tontine.TontineStock;
import com.optimize.elykia.core.entity.stock.TontineStockMovement;
import com.optimize.elykia.core.enumaration.CreditStatus;
import com.optimize.elykia.core.enumaration.StockRequestStatus;
import com.optimize.elykia.core.enumaration.TontineDeliveryOrderStatus;
import com.optimize.elykia.core.enumaration.TontineMemberDeliveryStatus;
import com.optimize.elykia.core.enumaration.TontineMemberFrequency;
import com.optimize.elykia.core.enumaration.TontineSessionStatus;
import com.optimize.elykia.core.enumaration.TontineStockMovementType;
import com.optimize.elykia.core.repository.ArticlesRepository;
import com.optimize.elykia.core.repository.CreditArticlesRepository;
import com.optimize.elykia.core.repository.CreditRepository;
import com.optimize.elykia.core.repository.CreditTimelineRepository;
import com.optimize.elykia.core.repository.TontineCollectionRepository;
import com.optimize.elykia.core.repository.TontineDeliveryRepository;
import com.optimize.elykia.core.repository.TontineMemberRepository;
import com.optimize.elykia.core.repository.TontineSessionRepository;
import com.optimize.elykia.core.repository.TontineStockMovementRepository;
import com.optimize.elykia.core.repository.StockTontineRequestRepository;
import com.optimize.elykia.core.repository.StockTontineRequestDeliveryLinkRepository;
import com.optimize.elykia.core.repository.TontineStockRepository;
import com.optimize.elykia.core.service.accounting.AccountingDayService;
import com.optimize.elykia.core.service.sale.RecoveryFieldPlanService;
import com.optimize.elykia.core.util.UserPermissionConstant;
import com.optimize.elykia.core.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
class TontineContributionDeliveryIntegrationTest extends IntegrationTestSupport {

    private static final String COLLECTOR = "commercial.tontine.chain";
    private static final String COLLECTION_REFERENCE = "COL-TONTINE-CHAIN-001";
    private static final String DELIVERY_REFERENCE = "LIV-TONTINE-CHAIN-001";
    private static final double DAILY_STAKE = 1_000.0;
    private static final double COLLECTION_AMOUNT = 31_000.0;
    private static final double EXPECTED_SOCIETY_SHARE = 1_000.0;
    private static final double EXPECTED_AVAILABLE_CONTRIBUTION = 30_000.0;

    @Autowired private TontineService tontineService;
    @Autowired private TontineDeliveryService tontineDeliveryService;
    @Autowired private ArticlesRepository articlesRepository;
    @Autowired private ClientRepository clientRepository;
    @Autowired private TontineSessionRepository sessionRepository;
    @Autowired private TontineMemberRepository memberRepository;
    @Autowired private TontineCollectionRepository collectionRepository;
    @Autowired private TontineDeliveryRepository deliveryRepository;
    @Autowired private TontineStockRepository tontineStockRepository;
    @Autowired private TontineStockMovementRepository tontineStockMovementRepository;
    @Autowired private CreditRepository creditRepository;
    @Autowired private CreditArticlesRepository creditArticlesRepository;
    @Autowired private CreditTimelineRepository creditTimelineRepository;
    @Autowired private AccountingDayService accountingDayService;
    @Autowired private RecoveryFieldPlanService recoveryFieldPlanService;
    @Autowired private StockTontineRequestRepository stockTontineRequestRepository;
    @Autowired private StockTontineRequestDeliveryLinkRepository stockTontineRequestDeliveryLinkRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private ParameterRepository parameterRepository;

    @MockBean private UserService userService;
    @MockBean private User currentUser;

    @Test
    void contributeThenDeliverTontine_persistsAllocationDeliveryCreditAndStockLedgerAsOneBusinessChain() {
        // Given: the only member of an active annual session has a daily stake and one tontine article available.
        ensureSocietyShareVersionV2();
        when(userService.getCurrentUser()).thenReturn(currentUser);
        when(currentUser.getUsername()).thenReturn(COLLECTOR);
        when(currentUser.is("GESTIONNAIRE")).thenReturn(false);
        when(currentUser.is("ADMIN")).thenReturn(false);

        Client client = persistClient("client.tontine.chain");
        TontineSession session = persistActiveSession();
        TontineMember member = persistMember(session, client);
        Articles article = persistArticle("TONTINE-CHAIN-ARTICLE", 10, 15_000.0, 30_000.0);
        TontineStock tontineStock = persistTontineStock(article, 1, 30_000.0);
        accountingDayService.ensureAccountingReadyForOperations();
        TontineCollectionDto contribution = contribution(member.getId(), COLLECTION_REFERENCE, COLLECTION_AMOUNT);
        CreateDeliveryDto delivery = delivery(member.getId(), article.getId(), DELIVERY_REFERENCE, 30_000.0);

        // When: the same mobile contribution is replayed, then after session close its available contribution is delivered.
        tontineService.recordCollection(contribution);
        tontineService.recordCollection(contribution);
        // Reload before close: the in-memory session still has totalRevenue=0 and would overwrite aggregates.
        TontineSession sessionToClose = sessionRepository.findById(session.getId()).orElseThrow();
        sessionToClose.setStatus(TontineSessionStatus.CLOSED);
        sessionRepository.saveAndFlush(sessionToClose);
        entityManager.clear();
        tontineDeliveryService.distributeTontineDelivery(delivery);
        entityManager.clear();

        // Then: the contribution is idempotent and its V1 allocation updates member and session aggregates exactly once.
        List<TontineCollection> collections = collectionRepository.findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(member.getId(),
                com.optimize.common.entities.enums.State.ENABLED);
        assertEquals(1, collections.size());
        TontineCollection persistedCollection = collectionRepository.findByReference(COLLECTION_REFERENCE).orElseThrow();
        assertEquals(member.getId(), persistedCollection.getTontineMember().getId());
        assertEquals(COLLECTOR, persistedCollection.getCommercialUsername());
        assertEquals(COLLECTION_AMOUNT, persistedCollection.getAmount());
        assertEquals(EXPECTED_SOCIETY_SHARE, persistedCollection.getSocietyShareAmount());
        assertEquals(LocalDate.now().withDayOfMonth(1), persistedCollection.getContributionMonth());
        assertFalse(persistedCollection.getIsDeliveryCollection());

        TontineMember persistedMember = memberRepository.findByIdWithClient(member.getId()).orElseThrow();
        assertEquals(COLLECTION_AMOUNT, persistedMember.getTotalContribution());
        assertEquals(EXPECTED_SOCIETY_SHARE, persistedMember.getSocietyShare());
        assertEquals(EXPECTED_AVAILABLE_CONTRIBUTION, persistedMember.getAvailableContribution());
        assertEquals(0, persistedMember.getValidatedMonths());
        assertEquals(30, persistedMember.getCurrentMonthDays());
        assertEquals(TontineMemberDeliveryStatus.DELIVERED, persistedMember.getDeliveryStatus());

        TontineSession persistedSession = sessionRepository.findById(session.getId()).orElseThrow();
        assertEquals(EXPECTED_SOCIETY_SHARE, persistedSession.getTotalRevenue());
        assertEquals(TontineSessionStatus.ENDED, persistedSession.getStatus());

        // Then: the delivery consumes exactly the allocated available contribution and preserves its business reference.
        TontineDelivery persistedDelivery = deliveryRepository.findByTontineMemberId(member.getId()).orElseThrow();
        assertEquals(DELIVERY_REFERENCE, persistedDelivery.getReference());
        assertEquals(COLLECTOR, persistedDelivery.getCommercialUsername());
        assertEquals(EXPECTED_AVAILABLE_CONTRIBUTION, persistedDelivery.getTotalAmount());
        assertEquals(0.0, persistedDelivery.getRemainingBalance());
        assertEquals(1, persistedDelivery.getItems().size());
        assertEquals(article.getId(), persistedDelivery.getItems().iterator().next().getArticles().getId());
        assertEquals(1, persistedDelivery.getItems().iterator().next().getQuantity());
        assertEquals(EXPECTED_AVAILABLE_CONTRIBUTION, persistedDelivery.getItems().iterator().next().getUnitPrice());

        // Then: the delivery creates a settled tontine credit and exactly one accounting timeline as its payment evidence.
        Credit tontineCredit = creditRepository.findAll().stream()
                .filter(credit -> credit.getClient().getId().equals(client.getId()))
                .findFirst()
                .orElseThrow();
        assertEquals(CreditStatus.SETTLED, tontineCredit.getStatus());
        assertEquals(EXPECTED_AVAILABLE_CONTRIBUTION, tontineCredit.getTotalAmount());
        assertEquals(EXPECTED_AVAILABLE_CONTRIBUTION, tontineCredit.getTotalAmountPaid());
        assertEquals(0.0, tontineCredit.getTotalAmountRemaining());
        assertEquals(COLLECTOR, tontineCredit.getCollector());
        java.util.Set<CreditArticles> creditArticles = creditArticlesRepository.findByCredit_id(tontineCredit.getId());
        assertEquals(1, creditArticles.size());
        assertEquals(article.getId(), creditArticles.iterator().next().getArticles().getId());
        assertEquals(1, creditArticles.iterator().next().getQuantity());
        assertEquals(1, creditTimelineRepository.findByCredit_id(tontineCredit.getId()).size());
        CreditTimeline creditTimeline = creditTimelineRepository.findByCredit_id(tontineCredit.getId()).get(0);
        assertEquals(EXPECTED_AVAILABLE_CONTRIBUTION, creditTimeline.getAmount());
        assertEquals(COLLECTOR, creditTimeline.getCollector());
        assertNotNull(creditTimeline.getDailyAccountancy());

        // Then: only tontine stock is decremented; its ledger is linked to the delivery and the resulting credit.
        assertEquals(10, articlesRepository.findById(article.getId()).orElseThrow().getStockQuantity());
        TontineStock persistedStock = tontineStockRepository.findById(tontineStock.getId()).orElseThrow();
        assertEquals(1, persistedStock.getTotalQuantity());
        assertEquals(0, persistedStock.getAvailableQuantity());
        assertEquals(1, persistedStock.getDistributedQuantity());
        assertEquals(0, persistedStock.getQuantityReturned());
        assertEquals(30_000.0, persistedStock.getWeightedAverageUnitPrice());

        TontineStockMovement deliveryMovement = tontineStockMovementRepository.findAll().stream()
                .filter(movement -> movement.getMovementType() == TontineStockMovementType.TONTINE_DELIVERY)
                .filter(movement -> tontineCredit.getId().equals(movement.getCreditId()))
                .findFirst()
                .orElseThrow();
        assertEquals(persistedStock.getId(), deliveryMovement.getTontineStockId());
        assertEquals(article.getId(), deliveryMovement.getArticleId());
        assertEquals(COLLECTOR, deliveryMovement.getCollector());
        assertEquals(1, deliveryMovement.getQuantityBefore());
        assertEquals(1, deliveryMovement.getQuantityMoved());
        assertEquals(0, deliveryMovement.getQuantityAfter());
        assertEquals(tontineCredit.getReference(), deliveryMovement.getCreditReference());
        assertEquals(persistedDelivery.getId(), deliveryMovement.getTontineDeliveryId());
        assertEquals(DELIVERY_REFERENCE, deliveryMovement.getTontineDeliveryReference());
    }

    @Test
    void pendingOrderReservesItsArticlesInTheCommercialTontineStock() {
        // Given: an open session and a member whose order is recorded but not delivered.
        ensureSocietyShareVersionV2();
        when(userService.getCurrentUser()).thenReturn(currentUser);
        when(currentUser.getUsername()).thenReturn(COLLECTOR);
        when(currentUser.is("GESTIONNAIRE")).thenReturn(false);
        when(currentUser.is("ADMIN")).thenReturn(false);
        Client client = persistClient("client.tontine.reservation");
        // Session unique par année : celle de l'autre test existe déjà, on ouvre l'année précédente.
        TontineSession session = persistActiveSession(LocalDate.now().getYear() - 1);
        TontineMember member = persistMember(session, client);
        Articles article = persistArticle("TONTINE-RESERVATION-ARTICLE", 10, 50.0, 100.0);
        persistTontineStock(article, 5, 100.0);

        // When: the order is created (no stock movement for an order).
        tontineDeliveryService.createDelivery(delivery(member.getId(), article.getId(), "LIV-RESERVATION-1", 100.0));
        entityManager.clear();

        // Then: the grouped query reserves one unit of this article for the commercial, on PostgreSQL.
        // Other tests of this class share the database and may leave their own open orders.
        List<Object[]> reserved = deliveryRepository.reservedQuantitiesByArticle(COLLECTOR, java.util.EnumSet.of(
                TontineMemberDeliveryStatus.PENDING, TontineMemberDeliveryStatus.VALIDATED));
        Object[] row = reserved.stream()
                .filter(candidate -> article.getId().equals(((Number) candidate[0]).longValue()))
                .findFirst()
                .orElseThrow();
        assertEquals(1L, ((Number) row[1]).longValue());
        assertEquals(1L, ((Number) row[2]).longValue());
        assertTrue(deliveryRepository.reservedQuantitiesByArticle("OTHER-COMMERCIAL", java.util.EnumSet.of(
                TontineMemberDeliveryStatus.PENDING, TontineMemberDeliveryStatus.VALIDATED)).isEmpty());
    }

    @Test
    void orderCeilingIsEnforcedOnCreationAndOnModification() {
        // Given: a member of a past session whose stake projects a 3 000 FCFA ceiling (10 months x 30 days x 10).
        ensureSocietyShareVersionV2();
        when(userService.getCurrentUser()).thenReturn(currentUser);
        when(currentUser.getUsername()).thenReturn(COLLECTOR);
        when(currentUser.is("GESTIONNAIRE")).thenReturn(false);
        when(currentUser.is("ADMIN")).thenReturn(false);
        Client client = persistClient("client.tontine.ceiling");
        TontineSession session = persistActiveSession(LocalDate.now().getYear() - 2);
        TontineMember member = persistMember(session, client, 10.0);
        Articles article = persistArticle("TONTINE-CEILING-ARTICLE", 10, 1_000.0, 2_000.0);

        // When / Then: an order above the ceiling is refused with the ceiling and the excess in French format.
        CreateDeliveryDto tooLarge = delivery(member.getId(), article.getId(), "LIV-CEILING-0", 2_000.0);
        tooLarge.getItems().get(0).setQuantity(2);
        com.optimize.common.entities.exception.CustomValidationException refusedCreation = org.junit.jupiter.api.Assertions.assertThrows(
                com.optimize.common.entities.exception.CustomValidationException.class,
                () -> tontineDeliveryService.createDelivery(tooLarge));
        assertTrue(refusedCreation.getMessage().contains("4 000 FCFA"), refusedCreation.getMessage());
        assertTrue(refusedCreation.getMessage().contains("plafond de ce membre (3 000 FCFA) de 1 000 FCFA"),
                refusedCreation.getMessage());
        entityManager.clear();
        assertTrue(deliveryRepository.findByTontineMemberId(member.getId()).isEmpty());

        // Given: an order within the ceiling is recorded.
        var created = tontineDeliveryService.createDelivery(
                delivery(member.getId(), article.getId(), "LIV-CEILING-1", 2_000.0));
        entityManager.clear();

        // When / Then: raising it above the ceiling through PUT /items is refused and nothing changes.
        DeliveryItemDto doubled = new DeliveryItemDto();
        doubled.setArticleId(article.getId());
        doubled.setQuantity(2);
        doubled.setUnitPrice(2_000.0);
        com.optimize.common.entities.exception.CustomValidationException refusedEdit = org.junit.jupiter.api.Assertions.assertThrows(
                com.optimize.common.entities.exception.CustomValidationException.class,
                () -> tontineDeliveryService.replaceItems(created.getId(), List.of(doubled)));
        assertTrue(refusedEdit.getMessage().contains("dépasse le plafond de ce membre (3 000 FCFA) de 1 000 FCFA"),
                refusedEdit.getMessage());
        entityManager.clear();
        TontineDelivery unchanged = deliveryRepository.findByTontineMemberId(member.getId()).orElseThrow();
        assertEquals(2_000.0, unchanged.getTotalAmount());
        assertEquals(1, unchanged.getItems().size());
        assertEquals(1, unchanged.getItems().iterator().next().getQuantity());

        // When / Then: an edit that stays at the ceiling is accepted and replaces the lines.
        DeliveryItemDto single = new DeliveryItemDto();
        single.setArticleId(article.getId());
        single.setQuantity(1);
        single.setUnitPrice(2_000.0);
        var edited = tontineDeliveryService.replaceItems(created.getId(), List.of(single));
        assertEquals(2_000.0, edited.getTotalAmount());
        assertEquals(1, edited.getItems().size());
    }

    @Test
    void deliveryCollectionIsTiedToTheHandoverAndPendingRemainderFollowsTheBalance() {
        ensureSocietyShareVersionV2();
        when(userService.getCurrentUser()).thenReturn(currentUser);
        when(currentUser.getUsername()).thenReturn(COLLECTOR);
        when(currentUser.is("GESTIONNAIRE")).thenReturn(false);
        when(currentUser.is("ADMIN")).thenReturn(false);
        when(currentUser.is("PROMOTER")).thenReturn(true);

        TontineSession session = reopenOrCreateCurrentSession();
        Client client = persistClient("client.tontine.handover." + System.nanoTime());
        TontineMember member = persistMember(session, client);
        Articles article = persistArticle("TONTINE-HANDOVER-" + System.nanoTime(), 4, 100.0, 10_000.0);

        CreateDeliveryDto missing = delivery(member.getId(), article.getId(), "LIV-NODATE-" + System.nanoTime(), 10_000.0);
        missing.setPlannedDeliveryDate(null);
        CustomValidationException missingDate = assertThrows(CustomValidationException.class,
                () -> tontineDeliveryService.createDelivery(missing));
        assertTrue(missingDate.getMessage().contains("obligatoire"), missingDate.getMessage());

        CreateDeliveryDto past = delivery(member.getId(), article.getId(), "LIV-PAST-" + System.nanoTime(), 10_000.0);
        past.setPlannedDeliveryDate(LocalDate.now().minusDays(1));
        CustomValidationException pastDate = assertThrows(CustomValidationException.class,
                () -> tontineDeliveryService.createDelivery(past));
        assertTrue(pastDate.getMessage().contains("passé"), pastDate.getMessage());

        CreateDeliveryDto order = delivery(member.getId(), article.getId(), "LIV-HANDOVER-" + System.nanoTime(), 10_000.0);
        order.setPlannedDeliveryDate(LocalDate.now().plusDays(2));
        var created = tontineDeliveryService.createDelivery(order);
        entityManager.clear();

        session.setStatus(TontineSessionStatus.CLOSED);
        sessionRepository.saveAndFlush(session);
        entityManager.clear();

        TontineCollectionDto topUp = contribution(member.getId(), "COL-TOPUP-" + System.nanoTime(), 2_650.0);
        topUp.setIsDeliveryCollection(true);
        topUp.setDeliveryId(created.getId());
        tontineService.recordCollection(topUp);
        entityManager.clear();

        TontineCollection savedTopUp = collectionRepository.findByReference(topUp.getReference()).orElseThrow();
        assertTrue(Boolean.TRUE.equals(savedTopUp.getIsDeliveryCollection()));
        assertTrue(Boolean.TRUE.equals(savedTopUp.getBalanceTopUp()));
        assertEquals(0.0, savedTopUp.getSocietyShareAmount());
        assertNotNull(savedTopUp.getDelivery());
        assertEquals(created.getId(), savedTopUp.getDelivery().getId());

        TontineDelivery refreshed = deliveryRepository.findById(created.getId()).orElseThrow();
        TontineMember refreshedMember = memberRepository.findById(member.getId()).orElseThrow();
        assertEquals(Math.max(0.0, refreshedMember.getAvailableContribution() - refreshed.getTotalAmount()),
                refreshed.getRemainingBalance());

        var field = recoveryFieldPlanService.getTontineMemberForField(member.getId());
        assertEquals(2_650.0, field.getDeliveryCollectionTotal());
        assertEquals(Math.max(0.0, refreshedMember.getTotalContribution() - 2_650.0), field.getRegularContribution());

        TontineDelivery scheduled = deliveryRepository.findById(created.getId()).orElseThrow();
        scheduled.setPlannedDeliveryDate(LocalDate.now().plusDays(1));
        deliveryRepository.saveAndFlush(scheduled);
        entityManager.clear();
        CustomValidationException notToday = assertThrows(CustomValidationException.class,
                () -> tontineDeliveryService.deliverDelivery(created.getId()));
        assertTrue(notToday.getMessage().contains("n'est possible que le"), notToday.getMessage());
    }

    @Test
    void cancellingAnOrderWhoseStockRequestIsDeliveredDropsTheLinkAndKeepsTheRequest() {
        ensureSocietyShareVersionV2();
        when(userService.getCurrentUser()).thenReturn(currentUser);
        when(currentUser.getUsername()).thenReturn(COLLECTOR);
        when(currentUser.is(org.mockito.ArgumentMatchers.anyString())).thenReturn(false);
        UserPermission permission = new UserPermission();
        permission.setName(UserPermissionConstant.CANCEL_TONTINE_ORDER);
        when(currentUser.getPermissions()).thenReturn(java.util.Set.of(permission));

        TontineSession session = reopenOrCreateCurrentSession();
        session.setStatus(TontineSessionStatus.CLOSED);
        sessionRepository.saveAndFlush(session);
        Client client = persistClient("client.tontine.cancel.delivered." + System.nanoTime());
        TontineMember member = persistMember(session, client);
        Articles article = persistArticle("TONTINE-CANCEL-DLV-" + System.nanoTime(), 4, 100.0, 5_000.0);
        var created = tontineDeliveryService.createDelivery(
                delivery(member.getId(), article.getId(), "LIV-CANCEL-DLV-" + System.nanoTime(), 5_000.0));
        entityManager.clear();

        StockTontineRequest request = new StockTontineRequest();
        request.setReference("TRQ-CANCEL-DLV-" + System.nanoTime());
        request.setCollector(COLLECTOR);
        request.setRequestDate(LocalDate.now());
        request.setStatus(StockRequestStatus.DELIVERED);
        request.setTotalSalePrice(5_000.0);
        request.setTotalPurchasePrice(100.0);
        request.setState(com.optimize.common.entities.enums.State.ENABLED);
        request = stockTontineRequestRepository.saveAndFlush(request);
        StockTontineRequestDeliveryLink link = new StockTontineRequestDeliveryLink();
        link.setStockTontineRequest(request);
        link.setDelivery(deliveryRepository.findById(created.getId()).orElseThrow());
        link.setState(com.optimize.common.entities.enums.State.ENABLED);
        stockTontineRequestDeliveryLinkRepository.saveAndFlush(link);
        entityManager.clear();

        tontineDeliveryService.cancelOrder(created.getId());
        entityManager.clear();

        assertEquals(TontineDeliveryOrderStatus.CANCELLED,
                deliveryRepository.findById(created.getId()).orElseThrow().getOrderStatus());
        StockTontineRequest kept = stockTontineRequestRepository.findById(request.getId()).orElseThrow();
        assertEquals(StockRequestStatus.DELIVERED, kept.getStatus());
        assertEquals(5_000.0, kept.getTotalSalePrice());
        assertTrue(stockTontineRequestDeliveryLinkRepository.findByDeliveryId(created.getId()).isEmpty());
        assertTrue(stockTontineRequestDeliveryLinkRepository.findByStockRequestId(request.getId()).isEmpty());
    }

    @Test
    void cancellingAnUndeliveredOrderCancelsItsStockRequestAndKeepsDeliveryCollections() {
        ensureSocietyShareVersionV2();
        when(userService.getCurrentUser()).thenReturn(currentUser);
        when(currentUser.getUsername()).thenReturn(COLLECTOR);
        when(currentUser.is(org.mockito.ArgumentMatchers.anyString())).thenReturn(false);
        UserPermission permission = new UserPermission();
        permission.setName(UserPermissionConstant.CANCEL_TONTINE_ORDER);
        when(currentUser.getPermissions()).thenReturn(java.util.Set.of(permission));

        TontineSession session = reopenOrCreateCurrentSession();
        session.setStatus(TontineSessionStatus.CLOSED);
        sessionRepository.saveAndFlush(session);
        Client client = persistClient("client.tontine.cancel." + System.nanoTime());
        TontineMember member = persistMember(session, client);
        Articles article = persistArticle("TONTINE-CANCEL-" + System.nanoTime(), 4, 100.0, 5_000.0);
        var created = tontineDeliveryService.createDelivery(
                delivery(member.getId(), article.getId(), "LIV-CANCEL-" + System.nanoTime(), 5_000.0));
        entityManager.clear();

        StockTontineRequest request = new StockTontineRequest();
        request.setReference("TRQ-CANCEL-" + System.nanoTime());
        request.setCollector(COLLECTOR);
        request.setRequestDate(LocalDate.now());
        request.setStatus(StockRequestStatus.VALIDATED);
        request.setTotalSalePrice(5_000.0);
        request.setTotalPurchasePrice(100.0);
        request.setState(com.optimize.common.entities.enums.State.ENABLED);
        request = stockTontineRequestRepository.saveAndFlush(request);
        StockTontineRequestDeliveryLink link = new StockTontineRequestDeliveryLink();
        link.setStockTontineRequest(request);
        link.setDelivery(deliveryRepository.findById(created.getId()).orElseThrow());
        link.setState(com.optimize.common.entities.enums.State.ENABLED);
        stockTontineRequestDeliveryLinkRepository.saveAndFlush(link);

        entityManager.clear();

        tontineDeliveryService.cancelOrder(created.getId());
        entityManager.clear();

        TontineDelivery cancelled = deliveryRepository.findById(created.getId()).orElseThrow();
        assertEquals(TontineDeliveryOrderStatus.CANCELLED, cancelled.getOrderStatus());
        assertEquals(COLLECTOR, cancelled.getCancelledBy());
        assertNotNull(cancelled.getCancelledAt());
        assertEquals(StockRequestStatus.CANCELLED,
                stockTontineRequestRepository.findById(request.getId()).orElseThrow().getStatus());
        assertTrue(deliveryRepository.findByTontineMemberId(member.getId()).isEmpty());

        var replacement = tontineDeliveryService.createDelivery(
                delivery(member.getId(), article.getId(), "LIV-CANCEL-NEXT-" + System.nanoTime(), 5_000.0));
        assertNotNull(replacement.getId());
        assertEquals(TontineMemberDeliveryStatus.PENDING,
                memberRepository.findById(member.getId()).orElseThrow().getDeliveryStatus());
    }

    @Test
    void topUpBeforeTheOrderIsLinkedOnArrivalAndReleasedWhenTheOrderIsCancelled() {
        ensureSocietyShareVersionV2();
        when(userService.getCurrentUser()).thenReturn(currentUser);
        when(currentUser.getUsername()).thenReturn(COLLECTOR);
        when(currentUser.is(org.mockito.ArgumentMatchers.anyString())).thenReturn(false);
        UserPermission permission = new UserPermission();
        permission.setName(UserPermissionConstant.CANCEL_TONTINE_ORDER);
        when(currentUser.getPermissions()).thenReturn(java.util.Set.of(permission));

        TontineSession session = reopenOrCreateCurrentSession();
        Client client = persistClient("client.tontine.topup." + System.nanoTime());
        TontineMember member = persistMember(session, client, 2_000.0);
        Articles article = persistArticle("TONTINE-TOPUP-" + System.nanoTime(), 4, 100.0, 5_000.0);
        String reference = "LIV-BEFORE-" + System.nanoTime();

        TontineCollectionDto early = contribution(member.getId(), "COL-BEFORE-" + System.nanoTime(), 5_000.0);
        early.setIsDeliveryCollection(true);
        early.setDeliveryReference(reference);
        tontineService.recordCollection(early);
        entityManager.clear();

        TontineCollection pending = collectionRepository.findByReference(early.getReference()).orElseThrow();
        assertNull(pending.getDelivery());
        assertEquals(reference, pending.getDeliveryClientReference());
        assertEquals(0.0, pending.getSocietyShareAmount());
        assertTrue(Boolean.TRUE.equals(pending.getBalanceTopUp()));

        var created = tontineDeliveryService.createDelivery(
                delivery(member.getId(), article.getId(), reference, 5_000.0));
        entityManager.clear();

        TontineCollection linked = collectionRepository.findByReference(early.getReference()).orElseThrow();
        assertEquals(created.getId(), linked.getDelivery().getId());
        TontineMember afterTopUp = memberRepository.findById(member.getId()).orElseThrow();
        TontineDelivery order = deliveryRepository.findById(created.getId()).orElseThrow();
        assertEquals(0.0, TontineOrderBalance.of(afterTopUp.getAvailableContribution(), order.getTotalAmount(), false).amountDue());
        assertTrue(afterTopUp.getAvailableContribution() >= 5_000.0);

        tontineDeliveryService.cancelOrder(created.getId());
        entityManager.clear();

        TontineCollection released = collectionRepository.findByReference(early.getReference()).orElseThrow();
        assertNull(released.getDelivery());
        assertEquals(reference, released.getDeliveryClientReference());
        assertEquals(afterTopUp.getAvailableContribution(),
                memberRepository.findById(member.getId()).orElseThrow().getAvailableContribution());

        var next = tontineDeliveryService.createDelivery(
                delivery(member.getId(), article.getId(), "LIV-AFTER-" + System.nanoTime(), 5_000.0));
        assertNotNull(next.getId());
        entityManager.clear();
        assertNull(collectionRepository.findByReference(early.getReference()).orElseThrow().getDelivery());
    }

    private TontineSession reopenOrCreateCurrentSession() {
        int year = LocalDate.now().getYear();
        return sessionRepository.findByYear(year)
                .map(existing -> {
                    existing.setStatus(TontineSessionStatus.CLOSED);
                    return sessionRepository.saveAndFlush(existing);
                })
                .orElseGet(() -> {
                    TontineSession created = persistActiveSession(year);
                    created.setStatus(TontineSessionStatus.CLOSED);
                    return sessionRepository.saveAndFlush(created);
                });
    }

    private void ensureSocietyShareVersionV2() {
        // Profil test : auto-initialize désactivé — forcer V2 sans event de migration.
        parameterRepository.findByKey(TontineParameterConstant.SOCIETY_SHARE_VERSION)
                .ifPresentOrElse(existing -> {
                    existing.setValue(TontineParameterConstant.SOCIETY_SHARE_VERSION_V2);
                    parameterRepository.saveAndFlush(existing);
                }, () -> {
                    Parameter parameter = new Parameter();
                    parameter.setKey(TontineParameterConstant.SOCIETY_SHARE_VERSION);
                    parameter.setValue(TontineParameterConstant.SOCIETY_SHARE_VERSION_V2);
                    parameter.setDescription("Forced V2 for contribution/delivery IT");
                    parameterRepository.saveAndFlush(parameter);
                });
    }

    private TontineCollectionDto contribution(Long memberId, String reference, double amount) {
        TontineCollectionDto dto = new TontineCollectionDto();
        dto.setMemberId(memberId);
        dto.setAmount(amount);
        dto.setReference(reference);
        dto.setConfirmedAmount(amount);
        dto.setOperationConsentCode("consent-" + reference);
        dto.setSyncConsentCode("sync-" + reference);
        return dto;
    }

    private CreateDeliveryDto delivery(Long memberId, Long articleId, String reference, double unitPrice) {
        DeliveryItemDto item = new DeliveryItemDto();
        item.setArticleId(articleId);
        item.setQuantity(1);
        item.setUnitPrice(unitPrice);

        CreateDeliveryDto dto = new CreateDeliveryDto();
        dto.setTontineMemberId(memberId);
        dto.setReference(reference);
        dto.setRequestDate(LocalDateTime.now());
        dto.setPlannedDeliveryDate(LocalDate.now());
        dto.setItems(List.of(item));
        dto.setOperationConsentCode("consent-" + reference);
        dto.setSyncConsentCode("sync-" + reference);
        return dto;
    }

    private Client persistClient(String code) {
        Client client = new Client();
        client.setFirstname("Client");
        client.setLastname("Tontine Chain");
        client.setCode(code);
        client.setPhone("0700000456");
        client.setCollector(COLLECTOR);
        client.setTontineCollector(COLLECTOR);
        client.setClientType(ClientType.CLIENT);
        return clientRepository.saveAndFlush(client);
    }

    private TontineSession persistActiveSession() {
        return persistActiveSession(LocalDate.now().getYear());
    }

    private TontineSession persistActiveSession(int year) {
        return sessionRepository.findByYear(year)
                .map(existing -> {
                    existing.setStatus(TontineSessionStatus.ACTIVE);
                    return sessionRepository.saveAndFlush(existing);
                })
                .orElseGet(() -> {
                    TontineSession session = new TontineSession();
                    session.setYear(year);
                    session.setStartDate(LocalDate.of(year, 1, 1));
                    session.setEndDate(LocalDate.of(year, 12, 31));
                    session.setStatus(TontineSessionStatus.ACTIVE);
                    session.setTotalRevenue(0.0);
                    return sessionRepository.saveAndFlush(session);
                });
    }

    private TontineMember persistMember(TontineSession session, Client client) {
        return persistMember(session, client, DAILY_STAKE);
    }

    private TontineMember persistMember(TontineSession session, Client client, double dailyStake) {
        TontineMember member = new TontineMember();
        member.setTontineSession(session);
        member.setClient(client);
        member.setRegistrationDate(LocalDateTime.of(session.getStartDate(), java.time.LocalTime.NOON));
        member.setFrequency(TontineMemberFrequency.DAILY);
        member.setAmount(dailyStake);
        member.setTotalContribution(0.0);
        member.setSocietyShare(0.0);
        member.setAvailableContribution(0.0);
        member.setValidatedMonths(0);
        member.setCurrentMonthDays(0);
        member.setDeliveryStatus(TontineMemberDeliveryStatus.SESSION_INPROGRESS);
        member.setCarnetVerified(false);

        TontineMemberAmountHistory amountHistory = new TontineMemberAmountHistory();
        amountHistory.setTontineMember(member);
        amountHistory.setAmount(dailyStake);
        amountHistory.setStartDate(session.getStartDate());
        member.getAmountHistory().add(amountHistory);

        return memberRepository.saveAndFlush(member);
    }

    private Articles persistArticle(String name, int warehouseQuantity, double purchasePrice, double creditSalePrice) {
        Articles article = new Articles();
        article.setName(name);
        article.setType("PACK");
        article.setMarque("Elykia");
        article.setModel("TONTINE-CHAIN");
        article.setStockQuantity(warehouseQuantity);
        article.setPurchasePrice(purchasePrice);
        article.setSellingPrice(creditSalePrice);
        article.setCreditSalePrice(creditSalePrice);
        return articlesRepository.saveAndFlush(article);
    }

    private TontineStock persistTontineStock(Articles article, int quantity, double unitPrice) {
        TontineStock stock = new TontineStock();
        stock.setCommercial(COLLECTOR);
        stock.setArticleId(article.getId());
        stock.setArticleName(article.getCommercialName());
        stock.setYear(LocalDate.now().getYear());
        stock.setTotalQuantity(quantity);
        stock.setAvailableQuantity(quantity);
        stock.setDistributedQuantity(0);
        stock.setQuantityReturned(0);
        stock.setUnitPrice(unitPrice);
        stock.setWeightedAverageUnitPrice(unitPrice);
        return tontineStockRepository.saveAndFlush(stock);
    }
}
