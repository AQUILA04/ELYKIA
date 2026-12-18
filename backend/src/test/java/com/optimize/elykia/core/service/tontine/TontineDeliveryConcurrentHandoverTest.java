package com.optimize.elykia.core.service.tontine;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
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
import com.optimize.elykia.core.entity.report.DailyOperationLog;
import com.optimize.elykia.core.entity.sale.Credit;
import com.optimize.elykia.core.entity.tontine.TontineDelivery;
import com.optimize.elykia.core.entity.tontine.TontineMember;
import com.optimize.elykia.core.entity.tontine.TontineMemberAmountHistory;
import com.optimize.elykia.core.entity.tontine.TontineSession;
import com.optimize.elykia.core.entity.tontine.TontineStock;
import com.optimize.elykia.core.enumaration.CreditStatus;
import com.optimize.elykia.core.enumaration.OperationType;
import com.optimize.elykia.core.enumaration.TontineDeliveryConflictReason;
import com.optimize.elykia.core.enumaration.TontineDeliveryOrderStatus;
import com.optimize.elykia.core.enumaration.TontineMemberDeliveryStatus;
import com.optimize.elykia.core.enumaration.TontineMemberFrequency;
import com.optimize.elykia.core.enumaration.TontineSessionStatus;
import com.optimize.elykia.core.enumaration.TontineStockMovementType;
import com.optimize.elykia.core.repository.ArticlesRepository;
import com.optimize.elykia.core.repository.ClientAccountMovementRepository;
import com.optimize.elykia.core.repository.CreditRepository;
import com.optimize.elykia.core.repository.DailyCommercialReportRepository;
import com.optimize.elykia.core.repository.DailyOperationLogRepository;
import com.optimize.elykia.core.repository.TontineDeliveryRepository;
import com.optimize.elykia.core.repository.TontineMemberRepository;
import com.optimize.elykia.core.repository.TontineSessionRepository;
import com.optimize.elykia.core.repository.TontineStockMovementRepository;
import com.optimize.elykia.core.repository.TontineStockRepository;
import com.optimize.elykia.core.service.accounting.AccountingDayService;
import com.optimize.elykia.core.service.tontine.conflict.TontineDeliveryDuplicateException;
import com.optimize.elykia.core.util.UserPermissionConstant;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * Remise tontine contre un PostgreSQL réel (migrations Flyway, dont
 * {@code uk1nxg7rnqtgkbc6rissq5wxq6x} et {@code uk_tontine_delivery_open_member}).
 * Le nom se termine par {@code Test} : Surefire lance cette classe. Un {@code *IT} ne part pas.
 */
@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.flyway.enabled=true",
        "spring.flyway.baseline-on-migrate=true",
        "spring.flyway.baseline-version=0",
        "spring.task.scheduling.enabled=false",
        "spring.datasource.hikari.maximum-pool-size=10"
})
class TontineDeliveryConcurrentHandoverTest {

    private static final int STOCK = 4;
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
        registry.add("spring.datasource.url", TontineDeliveryConcurrentHandoverTest::jdbcUrl);
        registry.add("spring.datasource.username", () -> "elykia");
        registry.add("spring.datasource.password", () -> "elykia");
    }

    private static String jdbcUrl() {
        if (POSTGRES != null) {
            return "jdbc:postgresql://" + POSTGRES.getHost() + ":" + POSTGRES.getMappedPort(5432) + "/elykia_test";
        }
        return "jdbc:postgresql://127.0.0.1:5432/elykia_handover_lock";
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
    @Autowired private DailyOperationLogRepository dailyOperationLogRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private PlatformTransactionManager transactionManager;

    @MockBean private UserService userService;
    @MockBean private User currentUser;

    @BeforeEach
    void administrator() {
        when(userService.getCurrentUser()).thenReturn(currentUser);
        when(currentUser.getUsername()).thenReturn("admin.handover");
        when(currentUser.is(anyString())).thenReturn(false);
        when(currentUser.is("ADMIN")).thenReturn(true);
        UserPermission permission = new UserPermission();
        permission.setName(UserPermissionConstant.CANCEL_TONTINE_DELIVERY);
        when(currentUser.getPermissions()).thenReturn(Set.of(permission));
        accountingDayService.ensureAccountingReadyForOperations();
    }

    @Test
    void secondHandoverWaitsOnTheMemberLockWhenTheRemainderIsZero() throws Exception {
        HandoverCase prepared = prepare("zero", 1_000.0, 1_000.0, true);
        TontineDeliveryDuplicateException duplicate = raceSecondHandover(prepared, false);

        assertEquals(TontineDeliveryConflictReason.ALREADY_DELIVERED, duplicate.getReason());
        assertEquals(1, activeSales(prepared.clientId()).size());
        assertEquals(1, deliveryMovements(prepared.deliveryId()).size());
        assertEquals(0, movementsOf(prepared.clientId()).size());
        assertEquals(STOCK - 1, stockLeft(prepared.stockId()));
        assertEquals(1, logs(prepared.collector(), OperationType.TONTINE_DELIVERY).size());
        assertEquals(1, logs(prepared.collector(), OperationType.CREDIT_COLLECTION).size());
        assertEquals(1, report(prepared.collector()).getTontineDeliveriesCount());
        assertEquals(1, report(prepared.collector()).getCollectionsCount());
        assertEquals(TontineMemberDeliveryStatus.DELIVERED, memberStatus(prepared.memberId()));

        TontineDeliveryDuplicateException replay = assertInstanceOf(TontineDeliveryDuplicateException.class,
                failureOf(() -> deliveryService.deliverDelivery(prepared.deliveryId())));
        assertEquals(TontineDeliveryConflictReason.ALREADY_DELIVERED, replay.getReason());
        assertEquals(1, activeSales(prepared.clientId()).size());
        assertEquals(1, deliveryMovements(prepared.deliveryId()).size());
    }

    @Test
    void secondHandoverWithARemainderFailsBeforeTheAccountMovementConstraint() throws Exception {
        HandoverCase prepared = prepare("remainder", 10_000.0, 6_000.0, true);
        TontineDeliveryDuplicateException duplicate = raceSecondHandover(prepared, false);

        assertEquals(TontineDeliveryConflictReason.ALREADY_DELIVERED, duplicate.getReason());
        assertNoCause(duplicate, DataIntegrityViolationException.class);
        assertEquals(1, activeSales(prepared.clientId()).size());
        assertEquals(1, movementsOf(prepared.clientId()).size());
        assertEquals(prepared.deliveryId(), movementsOf(prepared.clientId()).get(0).getTontineDelivery().getId());
        double remainder = deliveryRepository.findById(prepared.deliveryId()).orElseThrow().getRemainingBalance();
        assertTrue(remainder > 0);
        assertEquals(1_000.0 + remainder,
                accountRepository.findById(prepared.accountId()).orElseThrow().getAccountBalance(), 0.01);
        assertEquals(1, logs(prepared.collector(), OperationType.TONTINE_DELIVERY).size());
        assertEquals(1, logs(prepared.collector(), OperationType.CREDIT_COLLECTION).size());
    }

    @Test
    void secondDirectDeliveryWaitsOnTheMemberLock() throws Exception {
        HandoverCase prepared = prepare("direct", 8_000.0, 8_000.0, false);
        TontineDeliveryDuplicateException duplicate = raceSecondHandover(prepared, true);

        assertEquals(TontineDeliveryConflictReason.ALREADY_DELIVERED, duplicate.getReason());
        assertEquals(1, activeSales(prepared.clientId()).size());
        assertEquals(1, deliveryMovements(openDeliveryId(prepared.memberId())).size());
        assertEquals(STOCK - 1, stockLeft(prepared.stockId()));
    }

    @Test
    void cancelledDeliveryIsNotHandedOverAgainAndANewOneCanBe() {
        HandoverCase prepared = prepare("cancel", 5_000.0, 5_000.0, true);
        deliveryService.deliverDelivery(prepared.deliveryId());
        entityManager.clear();
        assertEquals(1, activeSales(prepared.clientId()).size());

        cancellationService.cancel(prepared.deliveryId(), "Mauvais panier");
        entityManager.clear();

        assertEquals(TontineDeliveryOrderStatus.CANCELLED,
                deliveryRepository.findById(prepared.deliveryId()).orElseThrow().getOrderStatus());
        assertEquals(0, activeSales(prepared.clientId()).size());
        assertEquals(STOCK, stockLeft(prepared.stockId()));
        assertTrue(deliveryMovements(prepared.deliveryId()).stream()
                .noneMatch(row -> row.getMovementType() == TontineStockMovementType.TONTINE_DELIVERY
                        && creditOfMovementIsActive(row.getCreditId())));

        CustomValidationException refused = assertInstanceOf(CustomValidationException.class,
                failureOf(() -> deliveryService.deliverDelivery(prepared.deliveryId())));
        assertTrue(refused.getMessage().contains("annulée"));
        assertEquals(0, activeSales(prepared.clientId()).size());

        var second = deliveryService.createDelivery(order(prepared, "LIV-NEW-" + prepared.suffix(), prepared.orderAmount()));
        entityManager.clear();
        deliveryService.deliverDelivery(second.getId());
        entityManager.clear();

        assertEquals(1, activeSales(prepared.clientId()).size());
        assertEquals(TontineMemberDeliveryStatus.DELIVERED, memberStatus(prepared.memberId()));
        assertEquals(second.getId(), openDeliveryId(prepared.memberId()));
        assertEquals(STOCK - 1, stockLeft(prepared.stockId()));
        assertEquals(1, deliveryMovements(second.getId()).size());
    }

    /**
     * Le fil titulaire garde le verrou. Le second appel doit être vu en attente
     * ({@code pg_locks} non accordé) avant que la première remise ne soit écrite.
     * S'il lisait le statut avant le verrou, il ne s'arrêterait pas et créerait une vente.
     */
    private TontineDeliveryDuplicateException raceSecondHandover(HandoverCase prepared, boolean direct)
            throws Exception {
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicReference<Throwable> holderError = new AtomicReference<>();
        TransactionTemplate holderTx = newTransaction();

        Thread holder = new Thread(() -> {
            try {
                holderTx.executeWithoutResult(status -> {
                    if (memberRepository.lockById(prepared.memberId()).isEmpty()) {
                        throw new IllegalStateException("membre absent");
                    }
                    locked.countDown();
                    await(release);
                    if (direct) {
                        deliveryService.distributeTontineDelivery(
                                order(prepared, "LIV-WIN-" + prepared.suffix(), prepared.orderAmount()));
                    } else {
                        deliveryService.deliverDelivery(prepared.deliveryId());
                    }
                });
            } catch (Throwable error) {
                holderError.set(error);
                locked.countDown();
                release.countDown();
            }
        }, "handover-holder");
        holder.start();
        assertTrue(locked.await(20, TimeUnit.SECONDS), "le verrou du membre n'a pas été pris");

        ExecutorService challengerPool = Executors.newSingleThreadExecutor();
        try {
            Future<Throwable> challenger = challengerPool.submit(() -> {
                try {
                    if (direct) {
                        deliveryService.distributeTontineDelivery(
                                order(prepared, "LIV-LOSE-" + prepared.suffix(), prepared.orderAmount()));
                    } else {
                        deliveryService.deliverDelivery(prepared.deliveryId());
                    }
                    return null;
                } catch (Throwable error) {
                    return error;
                }
            });

            long deadline = System.nanoTime() + Duration.ofSeconds(20).toNanos();
            boolean sawWait = false;
            while (System.nanoTime() < deadline) {
                if (challenger.isDone() || holderError.get() != null) {
                    break;
                }
                if (memberLocksWaiting() > 0) {
                    sawWait = true;
                    break;
                }
                Thread.sleep(50);
            }
            assertTrue(sawWait, "la seconde remise doit attendre le verrou de tontine_member. "
                    + describe(holderError.get(), challenger));
            release.countDown();
            holder.join(30_000);
            assertFalse(holder.isAlive(), "la première remise n'a pas fini");
            if (holderError.get() != null) {
                throw new AssertionError("la première remise a échoué", holderError.get());
            }
            Throwable failure = challenger.get(30, TimeUnit.SECONDS);
            assertFalse(failure == null, "la seconde remise a réussi");
            return duplicateOf(failure);
        } finally {
            release.countDown();
            try {
                holder.join(30_000);
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
            }
            challengerPool.shutdownNow();
        }
    }

    /**
     * Connexion à part du pool : le fil qui tient le verrou occupe déjà une connexion,
     * et l'EntityManager du test n'est pas utilisable depuis deux fils.
     */
    private int memberLocksWaiting() {
        try (Connection connection = DriverManager.getConnection(jdbcUrl(), "elykia", "elykia");
             var statement = connection.createStatement();
             var rows = statement.executeQuery("""
                     SELECT COUNT(*) FROM pg_stat_activity
                     WHERE datname = current_database()
                       AND wait_event_type = 'Lock'
                       AND pid <> pg_backend_pid()
                     """)) {
            rows.next();
            return rows.getInt(1);
        } catch (SQLException error) {
            throw new IllegalStateException(error);
        }
    }

    private TransactionTemplate newTransaction() {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return template;
    }

    private HandoverCase prepare(String name, double available, double orderAmount, boolean withOrder) {
        String suffix = name + Long.toUnsignedString(System.nanoTime());
        String collector = "c" + suffix;
        Client client = persistClient(collector, suffix);
        TontineSession session = persistClosedSession();
        TontineMember member = persistMember(session, client, available);
        Articles article = persistArticle(suffix, orderAmount);
        TontineStock stock = persistStock(article, collector, orderAmount);
        Long deliveryId = null;
        if (withOrder) {
            deliveryId = deliveryService.createDelivery(
                    order(member.getId(), article.getId(), "LIV-" + suffix, orderAmount)).getId();
        }
        entityManager.clear();
        return new HandoverCase(suffix, collector, client.getId(), client.getAccount().getId(),
                member.getId(), deliveryId, stock.getId(), article.getId(), orderAmount);
    }

    private CreateDeliveryDto order(HandoverCase prepared, String reference, double amount) {
        return order(prepared.memberId(), prepared.articleId(), reference, amount);
    }

    private CreateDeliveryDto order(Long memberId, Long articleId, String reference, double amount) {
        DeliveryItemDto item = new DeliveryItemDto();
        item.setArticleId(articleId);
        item.setQuantity(1);
        item.setUnitPrice(amount);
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

    private List<Credit> activeSales(Long clientId) {
        return creditRepository.findByClient_IdAndTypeOrderByBeginDateDesc(clientId, OperationType.TONTINE).stream()
                .filter(credit -> credit.getStatus() != CreditStatus.CANCELLED && !State.DELETED.equals(credit.getState()))
                .toList();
    }

    private List<com.optimize.elykia.core.entity.stock.TontineStockMovement> deliveryMovements(Long deliveryId) {
        return stockMovementRepository.findByTontineDeliveryIdAndMovementTypeOrderByIdAsc(
                deliveryId, TontineStockMovementType.TONTINE_DELIVERY);
    }

    private boolean creditOfMovementIsActive(Long creditId) {
        if (creditId == null) {
            return false;
        }
        return creditRepository.findById(creditId)
                .filter(credit -> credit.getStatus() != CreditStatus.CANCELLED && !State.DELETED.equals(credit.getState()))
                .isPresent();
    }

    private List<ClientAccountMovement> movementsOf(Long clientId) {
        return accountMovementRepository.findAll().stream()
                .filter(row -> row.getClient() != null && clientId.equals(row.getClient().getId()))
                .toList();
    }

    private List<DailyOperationLog> logs(String collector, OperationType type) {
        return dailyOperationLogRepository.findByDateAndCommercialUsername(LocalDate.now(), collector).stream()
                .filter(row -> row.getType() == type && row.getAmount() != null && row.getAmount() > 0)
                .toList();
    }

    private DailyCommercialReport report(String collector) {
        return dailyReportRepository.findByDateAndCommercialUsername(LocalDate.now(), collector).orElseThrow();
    }

    private int stockLeft(Long stockId) {
        return stockRepository.findById(stockId).orElseThrow().getAvailableQuantity();
    }

    private TontineMemberDeliveryStatus memberStatus(Long memberId) {
        return memberRepository.findById(memberId).orElseThrow().getDeliveryStatus();
    }

    private Long openDeliveryId(Long memberId) {
        return deliveryRepository.findByTontineMemberId(memberId).orElseThrow().getId();
    }

    private Client persistClient(String collector, String suffix) {
        Client client = new Client();
        client.setFirstname("Awa");
        client.setLastname("Handover");
        String compact = suffix.replaceAll("[^A-Za-z0-9]", "");
        client.setCode("h" + compact.substring(0, Math.min(12, compact.length())));
        client.setPhone("07" + String.format("%08d", Math.floorMod(System.nanoTime(), 100_000_000L)));
        client.setCollector(collector);
        client.setTontineCollector(collector);
        client.setClientType(ClientType.CLIENT);
        Account account = new Account();
        account.setAccountNumber("ACC-" + suffix);
        account.setAccountBalance(1_000.0);
        account.setStatus(AccountStatus.ACTIF);
        account.setClient(client);
        client.setAccount(account);
        return clientRepository.saveAndFlush(client);
    }

    private TontineSession persistClosedSession() {
        int year = LocalDate.now().getYear();
        // Une remise précédente a pu terminer la session (tous les membres livrés).
        // L'UPDATE passe par une autre connexion : le contexte de persistance du test
        // garderait sinon l'ancien statut.
        try (Connection connection = DriverManager.getConnection(jdbcUrl(), "elykia", "elykia");
             var update = connection.prepareStatement(
                     "UPDATE tontine_session SET status = 'CLOSED' WHERE year = ?")) {
            update.setInt(1, year);
            update.executeUpdate();
        } catch (SQLException error) {
            throw new IllegalStateException(error);
        }
        entityManager.clear();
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

    private TontineMember persistMember(TontineSession session, Client client, double available) {
        TontineMember member = new TontineMember();
        member.setTontineSession(session);
        member.setClient(client);
        member.setRegistrationDate(LocalDateTime.of(session.getStartDate(), java.time.LocalTime.NOON));
        member.setFrequency(TontineMemberFrequency.DAILY);
        member.setAmount(1_000.0);
        member.setTotalContribution(available);
        member.setSocietyShare(0.0);
        member.setAvailableContribution(available);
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

    private Articles persistArticle(String suffix, double price) {
        Articles article = new Articles();
        article.setName("HANDOVER-" + suffix);
        article.setType("PACK");
        article.setMarque("Elykia");
        article.setModel("H");
        article.setStockQuantity(10);
        article.setPurchasePrice(100.0);
        article.setSellingPrice(price);
        article.setCreditSalePrice(price);
        return articlesRepository.saveAndFlush(article);
    }

    private TontineStock persistStock(Articles article, String collector, double price) {
        TontineStock stock = new TontineStock();
        stock.setCommercial(collector);
        stock.setArticleId(article.getId());
        stock.setArticleName(article.getCommercialName());
        stock.setYear(LocalDate.now().getYear());
        stock.setTotalQuantity(STOCK);
        stock.setAvailableQuantity(STOCK);
        stock.setDistributedQuantity(0);
        stock.setQuantityReturned(0);
        stock.setUnitPrice(price);
        stock.setWeightedAverageUnitPrice(price);
        return stockRepository.saveAndFlush(stock);
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(20, TimeUnit.SECONDS)) {
                throw new IllegalStateException("attente dépassée");
            }
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(error);
        }
    }

    private static Throwable failureOf(Runnable call) {
        try {
            call.run();
            return null;
        } catch (Throwable error) {
            return error;
        }
    }

    private static TontineDeliveryDuplicateException duplicateOf(Throwable error) {
        for (Throwable current = error; current != null; current = current.getCause()) {
            if (current instanceof TontineDeliveryDuplicateException duplicate) {
                return duplicate;
            }
        }
        throw new AssertionError("TontineDeliveryDuplicateException attendue, obtenu " + error, error);
    }

    private static void assertNoCause(Throwable error, Class<? extends Throwable> type) {
        for (Throwable current = error; current != null; current = current.getCause()) {
            if (type.isInstance(current)) {
                throw new AssertionError("cause interdite " + type.getSimpleName(), error);
            }
        }
    }

    private static String describe(Throwable holderError, Future<Throwable> challenger) {
        String holder = holderError == null ? "titulaire silencieux" : holderError.toString();
        String second;
        try {
            second = challenger.isDone() ? String.valueOf(challenger.get()) : "second appel encore en cours";
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            second = error.toString();
        } catch (ExecutionException error) {
            second = error.toString();
        }
        return holder + " ; " + second;
    }

    private record HandoverCase(String suffix, String collector, Long clientId, Long accountId, Long memberId,
                                Long deliveryId, Long stockId, Long articleId, double orderAmount) {
    }
}
