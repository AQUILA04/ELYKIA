package com.optimize.elykia.core.service.tontine;

import com.optimize.common.entities.enums.State;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserPermission;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.client.entity.Account;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.enumeration.AccountStatus;
import com.optimize.elykia.client.enumeration.ClientType;
import com.optimize.elykia.client.repository.AccountRepository;
import com.optimize.elykia.client.repository.ClientRepository;
import com.optimize.elykia.core.dto.CreateDeliveryDto;
import com.optimize.elykia.core.dto.DeliveryItemDto;
import com.optimize.elykia.core.entity.ClientAccountMovement;
import com.optimize.elykia.core.entity.article.Articles;
import com.optimize.elykia.core.entity.report.DailyCommercialReport;
import com.optimize.elykia.core.entity.sale.Credit;
import com.optimize.elykia.core.entity.tontine.TontineDelivery;
import com.optimize.elykia.core.entity.tontine.TontineMember;
import com.optimize.elykia.core.entity.tontine.TontineMemberAmountHistory;
import com.optimize.elykia.core.entity.tontine.TontineSession;
import com.optimize.elykia.core.entity.tontine.TontineStock;
import com.optimize.elykia.core.enumaration.CreditStatus;
import com.optimize.elykia.core.enumaration.OperationType;
import com.optimize.elykia.core.enumaration.TontineDeliveryOrderStatus;
import com.optimize.elykia.core.enumaration.TontineMemberDeliveryStatus;
import com.optimize.elykia.core.enumaration.TontineMemberFrequency;
import com.optimize.elykia.core.enumaration.TontineSessionStatus;
import com.optimize.elykia.core.enumaration.TontineStockMovementType;
import com.optimize.elykia.core.repository.ArticlesRepository;
import com.optimize.elykia.core.repository.ClientAccountMovementRepository;
import com.optimize.elykia.core.repository.CreditRepository;
import com.optimize.elykia.core.repository.DailyCommercialReportRepository;
import com.optimize.elykia.core.repository.TontineDeliveryRepository;
import com.optimize.elykia.core.repository.TontineMemberRepository;
import com.optimize.elykia.core.repository.TontineSessionRepository;
import com.optimize.elykia.core.repository.TontineStockMovementRepository;
import com.optimize.elykia.core.repository.TontineStockRepository;
import com.optimize.elykia.core.service.accounting.AccountingDayService;
import com.optimize.elykia.core.util.UserPermissionConstant;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/**
 * Schéma réel : Flyway applique les migrations, dont l'unicité
 * {@code client_account_movement.tontine_delivery_id}. Hibernate create-drop ne suffit pas.
 */
@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.flyway.enabled=true",
        "spring.flyway.baseline-on-migrate=true",
        "spring.flyway.baseline-version=0"
})
class TontineDeliveredCancellationFlywayIT {

    private static final String COLLECTOR = "commercial.flyway.cancel";
    private static final double ORDER_AMOUNT = 6_000.0;
    private static final double AVAILABLE = 10_000.0;

    private static final boolean DOCKER = Files.exists(Path.of("/var/run/docker.sock"));
    private static final GenericContainer<?> POSTGRES = DOCKER ? new GenericContainer<>(
            DockerImageName.parse("postgres:16-alpine"))
            .withEnv("POSTGRES_DB", "elykia_test")
            .withEnv("POSTGRES_USER", "elykia")
            .withEnv("POSTGRES_PASSWORD", "elykia")
            .withExposedPorts(5432)
            .waitingFor(Wait.forLogMessage(".*database system is ready to accept connections.*\\n", 2))
            : null;

    static {
        if (POSTGRES != null) {
            POSTGRES.start();
        }
    }

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", TontineDeliveredCancellationFlywayIT::jdbcUrl);
        registry.add("spring.datasource.username", () -> "elykia");
        registry.add("spring.datasource.password", () -> "elykia");
    }

    private static String jdbcUrl() {
        if (POSTGRES != null) {
            return "jdbc:postgresql://" + POSTGRES.getHost() + ":" + POSTGRES.getMappedPort(5432) + "/elykia_test";
        }
        return "jdbc:postgresql://127.0.0.1:5432/elykia_flyway_cancel";
    }

    @Autowired private TontineDeliveryService deliveryService;
    @Autowired private TontineDeliveredCancellationService cancellationService;
    @Autowired private AccountingDayService accountingDayService;
    @Autowired private ClientRepository clientRepository;
    @Autowired private AccountRepository accountRepository;
    @Autowired private TontineSessionRepository sessionRepository;
    @Autowired private TontineMemberRepository memberRepository;
    @Autowired private TontineDeliveryRepository deliveryRepository;
    @Autowired private TontineStockRepository stockRepository;
    @Autowired private TontineStockMovementRepository stockMovementRepository;
    @Autowired private ArticlesRepository articlesRepository;
    @Autowired private CreditRepository creditRepository;
    @Autowired private ClientAccountMovementRepository accountMovementRepository;
    @Autowired private DailyCommercialReportRepository dailyReportRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private TransactionTemplate transactionTemplate;

    @MockBean private UserService userService;
    @MockBean private User currentUser;

    @Test
    void cancelRemainderDeliveryThenCreateAndHandOverANewOne() {
        when(userService.getCurrentUser()).thenReturn(currentUser);
        when(currentUser.getUsername()).thenReturn(COLLECTOR);
        when(currentUser.is(org.mockito.ArgumentMatchers.anyString())).thenReturn(false);
        when(currentUser.is("ADMIN")).thenReturn(true);
        UserPermission permission = new UserPermission();
        permission.setName(UserPermissionConstant.CANCEL_TONTINE_DELIVERY);
        when(currentUser.getPermissions()).thenReturn(Set.of(permission));

        accountingDayService.ensureAccountingReadyForOperations();
        Client client = persistClient();
        TontineSession session = persistClosedSession();
        TontineMember member = persistMember(session, client);
        Articles article = persistArticle();
        TontineStock stock = persistStock(article);
        double balanceBefore = client.getAccount().getAccountBalance();

        var first = deliveryService.createDelivery(order(member.getId(), article.getId(), "LIV-FLY-1-" + System.nanoTime()));
        entityManager.clear();
        deliveryService.deliverDelivery(first.getId());
        entityManager.clear();

        TontineDelivery handed = deliveryRepository.findById(first.getId()).orElseThrow();
        assertTrue(handed.getRemainingBalance() > 0, "le scénario doit verser un reliquat");
        assertEquals(1, movementsOf(client.getId()).size());
        assertEquals(handed.getId(), movementsOf(client.getId()).get(0).getTontineDelivery().getId());
        assertEquals(balanceBefore + handed.getRemainingBalance(),
                accountRepository.findById(client.getAccount().getId()).orElseThrow().getAccountBalance(), 0.01);

        cancellationService.cancel(handed.getId(), "Mauvais panier");
        entityManager.clear();

        TontineDelivery cancelled = deliveryRepository.findById(handed.getId()).orElseThrow();
        assertEquals(TontineDeliveryOrderStatus.CANCELLED, cancelled.getOrderStatus());
        assertEquals(COLLECTOR, cancelled.getCancelledBy());
        assertEquals("Mauvais panier", cancelled.getCancellationNote());

        List<ClientAccountMovement> afterCancel = movementsOf(client.getId());
        assertEquals(2, afterCancel.size());
        assertEquals(1, afterCancel.stream().filter(row -> row.getTontineDelivery() != null
                && handed.getId().equals(row.getTontineDelivery().getId())).count());
        ClientAccountMovement reversal = afterCancel.stream()
                .filter(row -> row.getTontineDelivery() == null)
                .findFirst()
                .orElseThrow();
        assertEquals(-handed.getRemainingBalance(), reversal.getAmount(), 0.01);
        assertTrue(reversal.getMovementType().contains("LIV-FLY-1")
                || reversal.getMovementType().startsWith("TONTINE_DELIVERY_DEPOSIT_REVERSAL"));
        assertEquals(balanceBefore,
                accountRepository.findById(client.getAccount().getId()).orElseThrow().getAccountBalance(), 0.01);

        TontineStock restored = stockRepository.findById(stock.getId()).orElseThrow();
        assertEquals(stock.getAvailableQuantity(), restored.getAvailableQuantity());
        assertTrue(stockMovementRepository.findByTontineDeliveryIdAndMovementTypeOrderByIdAsc(
                handed.getId(), TontineStockMovementType.TONTINE_DELIVERY_CANCEL).size() >= 1);

        Credit sale = creditRepository.findByClient_IdAndTypeOrderByBeginDateDesc(client.getId(), OperationType.TONTINE)
                .get(0);
        assertEquals(CreditStatus.CANCELLED, sale.getStatus());
        assertEquals(State.DELETED, sale.getState());

        TontineMember cleared = memberRepository.findById(member.getId()).orElseThrow();
        assertNull(openDeliveryOf(member.getId()));
        assertTrue(deliveryRepository.findByTontineMemberId(member.getId()).isEmpty());
        assertEquals(TontineMemberDeliveryStatus.PENDING, cleared.getDeliveryStatus());
        assertEquals(TontineSessionStatus.CLOSED, cleared.getTontineSession().getStatus());

        var second = deliveryService.createDelivery(order(member.getId(), article.getId(), "LIV-FLY-2-" + System.nanoTime()));
        entityManager.clear();
        deliveryService.deliverDelivery(second.getId());
        entityManager.clear();

        TontineDelivery current = openDeliveryOf(member.getId());
        assertNotNull(current);
        assertEquals(second.getId(), current.getId());
        assertEquals(TontineDeliveryOrderStatus.OPEN, current.getOrderStatus());
        assertEquals(TontineMemberDeliveryStatus.DELIVERED,
                memberRepository.findById(member.getId()).orElseThrow().getDeliveryStatus());

        TontineDelivery secondRow = deliveryRepository.findById(second.getId()).orElseThrow();
        assertTrue(secondRow.getRemainingBalance() > 0);
        long linkedToSecond = movementsOf(client.getId()).stream()
                .filter(row -> row.getTontineDelivery() != null
                        && second.getId().equals(row.getTontineDelivery().getId()))
                .count();
        assertEquals(1, linkedToSecond);
        assertEquals(balanceBefore + secondRow.getRemainingBalance(),
                accountRepository.findById(client.getAccount().getId()).orElseThrow().getAccountBalance(), 0.01);
        assertEquals(stock.getAvailableQuantity() - 1,
                stockRepository.findById(stock.getId()).orElseThrow().getAvailableQuantity());

        DailyCommercialReport report = dailyReportRepository
                .findByDateAndCommercialUsername(LocalDate.now(), client.getCollector())
                .orElseThrow();
        assertTrue(report.getTontineDeliveriesCount() >= 1);
        assertTrue(report.getCollectionsCount() >= 1);
    }

    private TontineDelivery openDeliveryOf(Long memberId) {
        return transactionTemplate.execute(status -> {
            TontineMember loaded = memberRepository.findById(memberId).orElseThrow();
            return loaded.getDelivery();
        });
    }

    private List<ClientAccountMovement> movementsOf(Long clientId) {
        return accountMovementRepository.findAll().stream()
                .filter(row -> row.getClient() != null && clientId.equals(row.getClient().getId()))
                .toList();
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
        client.setLastname("Flyway");
        client.setCode("flyway-" + System.nanoTime());
        client.setPhone("07" + String.format("%08d", System.nanoTime() % 100_000_000L));
        client.setCollector(COLLECTOR);
        client.setTontineCollector(COLLECTOR);
        client.setClientType(ClientType.CLIENT);
        Account account = new Account();
        account.setAccountNumber("ACC-" + System.nanoTime());
        account.setAccountBalance(1_000.0);
        account.setStatus(AccountStatus.ACTIF);
        account.setClient(client);
        client.setAccount(account);
        return clientRepository.saveAndFlush(client);
    }

    private TontineSession persistClosedSession() {
        int year = LocalDate.now().getYear();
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
        article.setName("FLYWAY-" + System.nanoTime());
        article.setType("PACK");
        article.setMarque("Elykia");
        article.setModel("FLY");
        article.setStockQuantity(10);
        article.setPurchasePrice(100.0);
        article.setSellingPrice(ORDER_AMOUNT);
        article.setCreditSalePrice(ORDER_AMOUNT);
        return articlesRepository.saveAndFlush(article);
    }

    private TontineStock persistStock(Articles article) {
        TontineStock stock = new TontineStock();
        stock.setCommercial(COLLECTOR);
        stock.setArticleId(article.getId());
        stock.setArticleName(article.getCommercialName());
        stock.setYear(LocalDate.now().getYear());
        stock.setTotalQuantity(4);
        stock.setAvailableQuantity(4);
        stock.setDistributedQuantity(0);
        stock.setQuantityReturned(0);
        stock.setUnitPrice(ORDER_AMOUNT);
        stock.setWeightedAverageUnitPrice(ORDER_AMOUNT);
        return stockRepository.saveAndFlush(stock);
    }
}
