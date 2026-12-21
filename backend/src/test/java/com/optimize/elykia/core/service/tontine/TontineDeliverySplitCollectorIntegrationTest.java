package com.optimize.elykia.core.service.tontine;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserPermission;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.client.entity.Account;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.enumeration.AccountStatus;
import com.optimize.elykia.client.enumeration.ClientType;
import com.optimize.elykia.client.repository.ClientRepository;
import com.optimize.elykia.core.dto.CreateDeliveryDto;
import com.optimize.elykia.core.dto.DeliveryItemDto;
import com.optimize.elykia.core.entity.article.Articles;
import com.optimize.elykia.core.entity.sale.Credit;
import com.optimize.elykia.core.entity.stock.TontineStockMovement;
import com.optimize.elykia.core.entity.tontine.TontineDelivery;
import com.optimize.elykia.core.entity.tontine.TontineMember;
import com.optimize.elykia.core.entity.tontine.TontineMemberAmountHistory;
import com.optimize.elykia.core.entity.tontine.TontineSession;
import com.optimize.elykia.core.entity.tontine.TontineStock;
import com.optimize.elykia.core.enumaration.CreditStatus;
import com.optimize.elykia.core.enumaration.OperationType;
import com.optimize.elykia.core.enumaration.TontineMemberDeliveryStatus;
import com.optimize.elykia.core.enumaration.TontineMemberFrequency;
import com.optimize.elykia.core.enumaration.TontineSessionStatus;
import com.optimize.elykia.core.enumaration.TontineStockMovementType;
import com.optimize.elykia.core.repository.ArticlesRepository;
import com.optimize.elykia.core.repository.CreditRepository;
import com.optimize.elykia.core.repository.TontineDeliveryRepository;
import com.optimize.elykia.core.repository.TontineMemberRepository;
import com.optimize.elykia.core.repository.TontineSessionRepository;
import com.optimize.elykia.core.repository.TontineStockMovementRepository;
import com.optimize.elykia.core.repository.TontineStockRepository;
import com.optimize.elykia.core.service.accounting.AccountingDayService;
import com.optimize.elykia.core.support.IntegrationTestSupport;
import com.optimize.elykia.core.util.UserPermissionConstant;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
class TontineDeliverySplitCollectorIntegrationTest extends IntegrationTestSupport {

    private static final String TONTINE_COMMERCIAL = "COM011";
    private static final String CREDIT_COMMERCIAL = "COM009";
    private static final double ORDER_AMOUNT = 6_000.0;
    private static final double AVAILABLE = 10_000.0;

    @Autowired private TontineDeliveryService deliveryService;
    @Autowired private TontineDeliveredCancellationService cancellationService;
    @Autowired private AccountingDayService accountingDayService;
    @Autowired private ClientRepository clientRepository;
    @Autowired private TontineSessionRepository sessionRepository;
    @Autowired private TontineMemberRepository memberRepository;
    @Autowired private TontineDeliveryRepository deliveryRepository;
    @Autowired private TontineStockRepository stockRepository;
    @Autowired private TontineStockMovementRepository stockMovementRepository;
    @Autowired private ArticlesRepository articlesRepository;
    @Autowired private CreditRepository creditRepository;
    @Autowired private EntityManager entityManager;

    @MockBean private UserService userService;
    @MockBean private User currentUser;

    @Test
    void deliverUsesTontineCommercialStockWhenCreditCollectorHasNone() {
        stubCommercialUser();
        accountingDayService.ensureAccountingReadyForOperations();
        Client client = persistClient();
        TontineSession session = persistClosedSession();
        TontineMember member = persistMember(session, client);
        Articles article = persistArticle();
        TontineStock tontineStock = persistStock(article, TONTINE_COMMERCIAL, 3);
        persistStock(article, CREDIT_COMMERCIAL, 0);

        var created = deliveryService.createDelivery(order(member.getId(), article.getId(), "LIV-SPLIT-OK-" + System.nanoTime()));
        entityManager.clear();
        deliveryService.deliverDelivery(created.getId());
        entityManager.clear();

        TontineDelivery delivered = deliveryRepository.findById(created.getId()).orElseThrow();
        assertEquals(TONTINE_COMMERCIAL, delivered.getCommercialUsername());
        Credit sale = creditRepository.findByClient_IdAndTypeOrderByBeginDateDesc(client.getId(), OperationType.TONTINE)
                .stream()
                .filter(credit -> credit.getStatus() == CreditStatus.SETTLED)
                .findFirst()
                .orElseThrow();
        assertEquals(TONTINE_COMMERCIAL, sale.getCollector());

        TontineStock afterTontine = stockRepository.findById(tontineStock.getId()).orElseThrow();
        assertEquals(2, afterTontine.getAvailableQuantity());
        TontineStock afterCredit = stockRepository
                .findByArticleIdAndCommercialAndYear(article.getId(), CREDIT_COMMERCIAL, LocalDate.now().getYear())
                .orElseThrow();
        assertEquals(0, afterCredit.getAvailableQuantity());

        TontineStockMovement movement = stockMovementRepository.findAll().stream()
                .filter(row -> row.getMovementType() == TontineStockMovementType.TONTINE_DELIVERY)
                .filter(row -> created.getId().equals(row.getTontineDeliveryId()))
                .findFirst()
                .orElseThrow();
        assertEquals(TONTINE_COMMERCIAL, movement.getCollector());
        assertEquals(tontineStock.getId(), movement.getTontineStockId());
    }

    @Test
    void deliverRefusesWhenOnlyTheCreditCollectorHasTontineStock() {
        stubCommercialUser();
        accountingDayService.ensureAccountingReadyForOperations();
        Client client = persistClient();
        TontineSession session = persistClosedSession();
        TontineMember member = persistMember(session, client);
        Articles article = persistArticle();
        persistStock(article, TONTINE_COMMERCIAL, 0);
        TontineStock creditStock = persistStock(article, CREDIT_COMMERCIAL, 5);

        var created = deliveryService.createDelivery(order(member.getId(), article.getId(), "LIV-SPLIT-KO-" + System.nanoTime()));
        entityManager.clear();

        CustomValidationException error = assertThrows(CustomValidationException.class,
                () -> deliveryService.deliverDelivery(created.getId()));
        assertTrue(error.getMessage().contains("Stock tontine insuffisant"));
        entityManager.clear();

        assertEquals(5, stockRepository.findById(creditStock.getId()).orElseThrow().getAvailableQuantity());
        assertEquals(TontineMemberDeliveryStatus.PENDING,
                memberRepository.findById(member.getId()).orElseThrow().getDeliveryStatus());
        assertTrue(creditRepository.findByClient_IdAndTypeOrderByBeginDateDesc(client.getId(), OperationType.TONTINE)
                .isEmpty());
    }

    @Test
    void cancelThenRedeliverRestocksAndDeductsTheTontineCommercial() {
        stubAdminUser();
        accountingDayService.ensureAccountingReadyForOperations();
        Client client = persistClient();
        TontineSession session = persistClosedSession();
        TontineMember member = persistMember(session, client);
        Articles article = persistArticle();
        TontineStock tontineStock = persistStock(article, TONTINE_COMMERCIAL, 2);
        TontineStock creditStock = persistStock(article, CREDIT_COMMERCIAL, 4);

        var first = deliveryService.createDelivery(order(member.getId(), article.getId(), "LIV-SPLIT-C1-" + System.nanoTime()));
        entityManager.clear();
        deliveryService.deliverDelivery(first.getId());
        entityManager.clear();
        assertEquals(1, stockRepository.findById(tontineStock.getId()).orElseThrow().getAvailableQuantity());
        assertEquals(4, stockRepository.findById(creditStock.getId()).orElseThrow().getAvailableQuantity());

        cancellationService.cancel(first.getId(), "Remise à refaire");
        entityManager.clear();
        assertEquals(2, stockRepository.findById(tontineStock.getId()).orElseThrow().getAvailableQuantity());
        assertEquals(4, stockRepository.findById(creditStock.getId()).orElseThrow().getAvailableQuantity());

        var second = deliveryService.createDelivery(order(member.getId(), article.getId(), "LIV-SPLIT-C2-" + System.nanoTime()));
        entityManager.clear();
        deliveryService.deliverDelivery(second.getId());
        entityManager.clear();

        assertEquals(1, stockRepository.findById(tontineStock.getId()).orElseThrow().getAvailableQuantity());
        assertEquals(4, stockRepository.findById(creditStock.getId()).orElseThrow().getAvailableQuantity());
        Credit sale = creditRepository.findByClient_IdAndTypeOrderByBeginDateDesc(client.getId(), OperationType.TONTINE)
                .stream()
                .filter(credit -> credit.getStatus() == CreditStatus.SETTLED)
                .findFirst()
                .orElseThrow();
        assertEquals(TONTINE_COMMERCIAL, sale.getCollector());
    }

    private void stubCommercialUser() {
        when(userService.getCurrentUser()).thenReturn(currentUser);
        when(currentUser.getUsername()).thenReturn(TONTINE_COMMERCIAL);
        when(currentUser.is(org.mockito.ArgumentMatchers.anyString())).thenReturn(false);
    }

    private void stubAdminUser() {
        stubCommercialUser();
        when(currentUser.is("ADMIN")).thenReturn(true);
        UserPermission permission = new UserPermission();
        permission.setName(UserPermissionConstant.CANCEL_TONTINE_DELIVERY);
        when(currentUser.getPermissions()).thenReturn(Set.of(permission));
    }

    private CreateDeliveryDto order(Long memberId, Long articleId, String reference) {
        DeliveryItemDto item = new DeliveryItemDto();
        item.setArticleId(articleId);
        item.setQuantity(1);
        item.setUnitPrice(ORDER_AMOUNT);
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

    private Client persistClient() {
        Client client = new Client();
        client.setFirstname("Awa");
        client.setLastname("Split");
        client.setCode("split-" + System.nanoTime());
        client.setPhone("07" + String.format("%08d", System.nanoTime() % 100_000_000L));
        client.setCollector(CREDIT_COMMERCIAL);
        client.setTontineCollector(TONTINE_COMMERCIAL);
        client.setClientType(ClientType.CLIENT);
        Account account = new Account();
        account.setAccountNumber("ACC-SPLIT-" + System.nanoTime());
        account.setAccountBalance(1_000.0);
        account.setStatus(AccountStatus.ACTIF);
        account.setClient(client);
        client.setAccount(account);
        return clientRepository.saveAndFlush(client);
    }

    private TontineSession persistClosedSession() {
        // Année dédiée : la session de l'année en cours est partagée par les autres IT.
        int year = LocalDate.now().getYear() + 8;
        return sessionRepository.findByYear(year)
                .map(existing -> {
                    existing.setStatus(TontineSessionStatus.CLOSED);
                    return sessionRepository.saveAndFlush(existing);
                })
                .orElseGet(() -> {
                    TontineSession session = new TontineSession();
                    session.setYear(year);
                    session.setStartDate(LocalDate.of(year, 1, 1));
                    session.setEndDate(LocalDate.of(year, 12, 31));
                    session.setStatus(TontineSessionStatus.CLOSED);
                    session.setTotalRevenue(0.0);
                    return sessionRepository.saveAndFlush(session);
                });
    }

    private TontineMember persistMember(TontineSession session, Client client) {
        TontineMember member = new TontineMember();
        member.setTontineSession(session);
        member.setClient(client);
        member.setRegistrationDate(LocalDateTime.of(session.getStartDate(), java.time.LocalTime.NOON));
        member.setFrequency(TontineMemberFrequency.DAILY);
        member.setAmount(1_000.0);
        member.setTotalContribution(AVAILABLE);
        member.setSocietyShare(0.0);
        member.setAvailableContribution(AVAILABLE);
        member.setValidatedMonths(0);
        member.setCurrentMonthDays(0);
        member.setDeliveryStatus(TontineMemberDeliveryStatus.PENDING);
        member.setCarnetVerified(false);
        TontineMemberAmountHistory history = new TontineMemberAmountHistory();
        history.setTontineMember(member);
        history.setAmount(1_000.0);
        history.setStartDate(session.getStartDate());
        member.getAmountHistory().add(history);
        return memberRepository.saveAndFlush(member);
    }

    private Articles persistArticle() {
        Articles article = new Articles();
        article.setName("SPLIT-" + System.nanoTime());
        article.setType("PACK");
        article.setMarque("Elykia");
        article.setModel("SPLIT");
        article.setStockQuantity(10);
        article.setPurchasePrice(2_000.0);
        article.setSellingPrice(ORDER_AMOUNT);
        article.setCreditSalePrice(ORDER_AMOUNT);
        return articlesRepository.saveAndFlush(article);
    }

    private TontineStock persistStock(Articles article, String commercial, int quantity) {
        TontineStock stock = new TontineStock();
        stock.setCommercial(commercial);
        stock.setArticleId(article.getId());
        stock.setArticleName(article.getCommercialName());
        stock.setYear(LocalDate.now().getYear());
        stock.setTotalQuantity(quantity);
        stock.setAvailableQuantity(quantity);
        stock.setDistributedQuantity(0);
        stock.setQuantityReturned(0);
        stock.setUnitPrice(ORDER_AMOUNT);
        stock.setWeightedAverageUnitPrice(ORDER_AMOUNT);
        return stockRepository.saveAndFlush(stock);
    }
}
