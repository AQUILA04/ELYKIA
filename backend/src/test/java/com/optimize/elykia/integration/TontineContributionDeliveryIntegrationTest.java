package com.optimize.elykia.integration;

import com.optimize.elykia.commercialstock.api.CommercialStockFacade;
import com.optimize.elykia.commercialstock.api.CommercialStockReferenceType;
import com.optimize.elykia.commercialstock.api.StockActivityType;
import com.optimize.elykia.commercialstock.api.StockInCommand;

import com.optimize.elykia.tontine.application.TontineSettings;

import com.optimize.elykia.tontine.domain.TontineMoney;

import com.optimize.elykia.tontine.application.TontineDeliveryService;
import com.optimize.elykia.tontine.application.TontineService;
import com.optimize.common.entities.util.TontineParameterConstant;
import com.optimize.common.securities.models.Parameter;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.repository.ParameterRepository;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.enumeration.ClientType;
import com.optimize.elykia.client.repository.ClientRepository;
import com.optimize.elykia.tontine.web.dto.CreateDeliveryDto;
import com.optimize.elykia.tontine.web.dto.DeliveryItemDto;
import com.optimize.elykia.tontine.web.dto.TontineCollectionDto;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.sale.domain.Credit;
import com.optimize.elykia.sale.domain.CreditArticles;
import com.optimize.elykia.sale.domain.CreditTimeline;
import com.optimize.elykia.tontine.domain.TontineCollection;
import com.optimize.elykia.tontine.domain.TontineDelivery;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineMemberAmountHistory;
import com.optimize.elykia.tontine.domain.TontineSession;
import com.optimize.elykia.sale.domain.CreditStatus;
import com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus;
import com.optimize.elykia.tontine.domain.TontineMemberFrequency;
import com.optimize.elykia.tontine.domain.TontineSessionStatus;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.sale.infrastructure.persistence.CreditArticlesRepository;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import com.optimize.elykia.sale.infrastructure.persistence.CreditTimelineRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineCollectionRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineDeliveryRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineSessionRepository;
import com.optimize.elykia.finance.application.AccountingDayService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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
    /** Mêmes états que TontineStockReservationService : toute commande non remise réserve son stock. */
    private static final java.util.EnumSet<TontineMemberDeliveryStatus> RESERVING_STATUSES = java.util.EnumSet.of(
            TontineMemberDeliveryStatus.PENDING, TontineMemberDeliveryStatus.ORDER_AWAITING,
            TontineMemberDeliveryStatus.VALIDATED, TontineMemberDeliveryStatus.READY);

    @Autowired private TontineService tontineService;
    @Autowired private TontineDeliveryService tontineDeliveryService;
    @Autowired private ArticlesRepository articlesRepository;
    @Autowired private ClientRepository clientRepository;
    @Autowired private TontineSessionRepository sessionRepository;
    @Autowired private TontineMemberRepository memberRepository;
    @Autowired private TontineCollectionRepository collectionRepository;
    @Autowired private TontineDeliveryRepository deliveryRepository;
    @Autowired private CreditRepository creditRepository;
    @Autowired private CreditArticlesRepository creditArticlesRepository;
    @Autowired private CreditTimelineRepository creditTimelineRepository;
    @Autowired private AccountingDayService accountingDayService;
    @Autowired private EntityManager entityManager;
    @Autowired private ParameterRepository parameterRepository;
    @Autowired private CommercialStockFacade commercialStockFacade;

    @MockitoBean private UserService userService;
    @MockitoBean private User currentUser;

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
        // Lot 2 : la remise consomme le stock continu du commercial (activité TONTINE), plus TontineStock.
        stockInCommercialTontine(article, 1, 30_000.0, 15_000.0);
        accountingDayService.ensureAccountingReadyForOperations();
        TontineCollectionDto contribution = contribution(member.getId(), COLLECTION_REFERENCE, COLLECTION_AMOUNT);
        CreateDeliveryDto delivery = delivery(member.getId(), article.getId(), DELIVERY_REFERENCE, 30_000.0);

        // Plafond d'une collecte configurable (décision q. 10, 5 × la mise par défaut) : ce scénario encaisse
        // 31 jours d'un coup, on relève le plafond pour lui seul.
        String previousFactor = setParameter(TontineSettings.COLLECTION_MAX_FACTOR, "31");

        // When: the same mobile contribution is replayed, then after session close its available contribution is delivered.
        try {
            tontineService.recordCollection(contribution);
            tontineService.recordCollection(contribution);
        } finally {
            setParameter(TontineSettings.COLLECTION_MAX_FACTOR, previousFactor);
        }
        // Reload before close: the in-memory session still has totalRevenue=0 and would overwrite aggregates.
        TontineSession sessionToClose = sessionRepository.findById(session.getId()).orElseThrow();
        sessionToClose.setStatus(TontineSessionStatus.CLOSED);
        sessionRepository.saveAndFlush(sessionToClose);
        entityManager.clear();
        tontineDeliveryService.distributeTontineDelivery(delivery);
        entityManager.clear();

        // Then: the contribution is idempotent and its V3 allocation updates member and session aggregates exactly once.
        List<TontineCollection> collections = collectionRepository.findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(member.getId(),
                com.optimize.common.entities.enums.State.ENABLED);
        assertEquals(1, collections.size());
        TontineCollection persistedCollection = collectionRepository.findByReference(COLLECTION_REFERENCE).orElseThrow();
        assertEquals(member.getId(), persistedCollection.getTontineMember().getId());
        assertEquals(COLLECTOR, persistedCollection.getCommercialUsername());
        assertEquals(COLLECTION_AMOUNT, TontineMoney.toDouble(persistedCollection.getAmount()));
        assertEquals(EXPECTED_SOCIETY_SHARE, TontineMoney.toDouble(persistedCollection.getSocietyShareAmount()));
        assertEquals(LocalDate.now().withDayOfMonth(1), persistedCollection.getContributionMonth());
        assertFalse(persistedCollection.getIsDeliveryCollection());

        TontineMember persistedMember = memberRepository.findByIdWithClient(member.getId()).orElseThrow();
        assertEquals(COLLECTION_AMOUNT, TontineMoney.toDouble(persistedMember.getTotalContribution()));
        assertEquals(EXPECTED_SOCIETY_SHARE, TontineMoney.toDouble(persistedMember.getSocietyShare()));
        assertEquals(EXPECTED_AVAILABLE_CONTRIBUTION, TontineMoney.toDouble(persistedMember.getAvailableContribution()));
        assertEquals(0, persistedMember.getValidatedMonths());
        // V3 ne tient plus le compteur de jours du mois courant : il reste à 0 après le recalcul.
        assertEquals(0, persistedMember.getCurrentMonthDays());
        assertEquals(TontineMemberDeliveryStatus.DELIVERED, persistedMember.getDeliveryStatus());

        TontineSession persistedSession = sessionRepository.findById(session.getId()).orElseThrow();
        assertEquals(EXPECTED_SOCIETY_SHARE, TontineMoney.toDouble(persistedSession.getTotalRevenue()));
        assertEquals(TontineSessionStatus.ENDED, persistedSession.getStatus());

        // Then: the delivery consumes exactly the allocated available contribution and preserves its business reference.
        TontineDelivery persistedDelivery = deliveryRepository.findByTontineMemberId(member.getId()).orElseThrow();
        assertEquals(DELIVERY_REFERENCE, persistedDelivery.getReference());
        assertEquals(COLLECTOR, persistedDelivery.getCommercialUsername());
        assertEquals(EXPECTED_AVAILABLE_CONTRIBUTION, TontineMoney.toDouble(persistedDelivery.getTotalAmount()));
        assertEquals(0.0, TontineMoney.toDouble(persistedDelivery.getRemainingBalance()));
        assertEquals(1, persistedDelivery.getItems().size());
        assertEquals(article.getId(), persistedDelivery.getItems().iterator().next().getArticles().getId());
        assertEquals(1, persistedDelivery.getItems().iterator().next().getQuantity());
        assertEquals(EXPECTED_AVAILABLE_CONTRIBUTION, TontineMoney.toDouble(persistedDelivery.getItems().iterator().next().getUnitPrice()));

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
        assertEquals(null, creditTimeline.getDailyAccountancy());

        // Then: the commercial's continuous TONTINE stock is consumed (warehouse untouched) at its FIFO layer cost.
        assertEquals(10, articlesRepository.findById(article.getId()).orElseThrow().getStockQuantity());
        assertEquals(0, commercialStockFacade.availableQuantity(COLLECTOR, article.getId(), StockActivityType.TONTINE));
        assertEquals(15_000.0, creditRepository.findById(tontineCredit.getId()).orElseThrow().getTotalPurchase());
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
        stockInCommercialTontine(article, 5, 100.0, 50.0);

        // When: the order is created (no stock movement for an order).
        tontineDeliveryService.createDelivery(delivery(member.getId(), article.getId(), "LIV-RESERVATION-1", 100.0));
        entityManager.clear();

        // Then: the grouped query reserves one unit of this article for the commercial, on PostgreSQL.
        // Commande d'un commercial sans droit de validation : elle attend la validation (ORDER_AWAITING) et réserve déjà.
        assertEquals(TontineMemberDeliveryStatus.ORDER_AWAITING,
                memberRepository.findByIdWithClient(member.getId()).orElseThrow().getDeliveryStatus());
        List<Object[]> reserved = deliveryRepository.reservedQuantitiesByArticle(COLLECTOR, RESERVING_STATUSES);
        assertEquals(1, reserved.size());
        assertEquals(article.getId(), ((Number) reserved.get(0)[0]).longValue());
        assertEquals(1L, ((Number) reserved.get(0)[1]).longValue());
        assertEquals(1L, ((Number) reserved.get(0)[2]).longValue());
        assertTrue(deliveryRepository.reservedQuantitiesByArticle("OTHER-COMMERCIAL", RESERVING_STATUSES).isEmpty());
    }

    @Test
    void orderCeilingIsEnforcedOnCreationAndOnModification() {
        // Given: a member of a past session whose stake projects a 3 300 FCFA ceiling (11 months x 30 days x 10).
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
        assertTrue(refusedCreation.getMessage().contains("plafond de ce membre (3 300 FCFA) de 700 FCFA"),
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
        assertTrue(refusedEdit.getMessage().contains("dépasse le plafond de ce membre (3 300 FCFA) de 700 FCFA"),
                refusedEdit.getMessage());
        entityManager.clear();
        TontineDelivery unchanged = deliveryRepository.findByTontineMemberId(member.getId()).orElseThrow();
        assertEquals(2_000.0, TontineMoney.toDouble(unchanged.getTotalAmount()));
        assertEquals(1, unchanged.getItems().size());
        assertEquals(1, unchanged.getItems().iterator().next().getQuantity());

        // When / Then: an edit that stays at the ceiling is accepted and replaces the lines.
        DeliveryItemDto single = new DeliveryItemDto();
        single.setArticleId(article.getId());
        single.setQuantity(1);
        single.setUnitPrice(2_000.0);
        var edited = tontineDeliveryService.replaceItems(created.getId(), List.of(single));
        assertEquals(2_000.0, TontineMoney.toDouble(edited.getTotalAmount()));
        assertEquals(1, edited.getItems().size());
    }

    private void ensureSocietyShareVersionV2() {
        // Le calcul est V3 uniquement. Le paramètre est aligné pour que la fixture reste lisible.
        parameterRepository.findByKey(TontineParameterConstant.SOCIETY_SHARE_VERSION)
                .ifPresentOrElse(existing -> {
                    existing.setValue(TontineParameterConstant.SOCIETY_SHARE_VERSION_V3);
                    parameterRepository.saveAndFlush(existing);
                }, () -> {
                    Parameter parameter = new Parameter();
                    parameter.setKey(TontineParameterConstant.SOCIETY_SHARE_VERSION);
                    parameter.setValue(TontineParameterConstant.SOCIETY_SHARE_VERSION_V3);
                    parameter.setDescription("Forced V3 for contribution/delivery IT");
                    parameterRepository.saveAndFlush(parameter);
                });
    }

    /** Écrit un paramètre et rend l'ancienne valeur ({@code null} s'il n'existait pas ; {@code null} le supprime). */
    private String setParameter(String key, String value) {
        Parameter existing = parameterRepository.findByKey(key).orElse(null);
        String previous = existing != null ? existing.getValue() : null;
        if (value == null) {
            if (existing != null) {
                parameterRepository.delete(existing);
                parameterRepository.flush();
            }
            return previous;
        }
        Parameter parameter = existing != null ? existing : new Parameter();
        parameter.setKey(key);
        parameter.setValue(value);
        if (existing == null) {
            parameter.setDescription("Integration test override");
        }
        parameterRepository.saveAndFlush(parameter);
        return previous;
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
        TontineSession session = new TontineSession();
        session.setYear(year);
        session.setName("Session annuelle " + year);
        session.setCode("ANNUELLE-" + year);
        session.setKind(com.optimize.elykia.tontine.domain.TontineSessionKind.ANNUAL);
        session.setStartDate(LocalDate.of(year, 1, 1));
        session.setEndDate(LocalDate.of(year, 12, 31));
        session.setStatus(TontineSessionStatus.ACTIVE);
        session.setTotalRevenue(TontineMoney.of(0.0));
        return sessionRepository.saveAndFlush(session);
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
        member.setAmount(TontineMoney.of(dailyStake));
        member.setTotalContribution(TontineMoney.of(0.0));
        member.setSocietyShare(TontineMoney.of(0.0));
        member.setAvailableContribution(TontineMoney.of(0.0));
        member.setValidatedMonths(0);
        member.setCurrentMonthDays(0);
        member.setDeliveryStatus(TontineMemberDeliveryStatus.SESSION_INPROGRESS);
        member.setCarnetVerified(false);

        TontineMemberAmountHistory amountHistory = new TontineMemberAmountHistory();
        amountHistory.setTontineMember(member);
        amountHistory.setAmount(TontineMoney.of(dailyStake));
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

    private void stockInCommercialTontine(Articles article, int quantity, double saleUnitPrice, double purchaseUnitPrice) {
        commercialStockFacade.stockIn(new StockInCommand(
                COLLECTOR,
                article.getId(),
                StockActivityType.TONTINE,
                quantity,
                purchaseUnitPrice,
                saleUnitPrice,
                CommercialStockReferenceType.STOCK_REQUEST,
                null,
                "SEED-TONTINE-CHAIN",
                null,
                LocalDate.now(),
                "test"));
    }
}
