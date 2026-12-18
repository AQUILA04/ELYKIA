package com.optimize.elykia.core.service.tontine;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.util.TontineParameterConstant;
import com.optimize.common.securities.models.Parameter;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.repository.ParameterRepository;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.enumeration.ClientType;
import com.optimize.elykia.client.repository.ClientRepository;
import com.optimize.elykia.core.dto.CreateDeliveryDto;
import com.optimize.elykia.core.dto.CreditTimelineDto;
import com.optimize.elykia.core.dto.CreditTimelineMobileDto;
import com.optimize.elykia.core.dto.DeliveryItemDto;
import com.optimize.elykia.core.dto.TontineCollectionDto;
import com.optimize.elykia.core.entity.article.Articles;
import com.optimize.elykia.core.entity.report.DailyCommercialReport;
import com.optimize.elykia.core.entity.report.DailyOperationLog;
import com.optimize.elykia.core.entity.sale.Credit;
import com.optimize.elykia.core.entity.sale.CreditTimeline;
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
import com.optimize.elykia.core.repository.ArticlesRepository;
import com.optimize.elykia.core.repository.CreditRepository;
import com.optimize.elykia.core.repository.CreditTimelineRepository;
import com.optimize.elykia.core.repository.DailyCommercialReportRepository;
import com.optimize.elykia.core.repository.DailyOperationLogRepository;
import com.optimize.elykia.core.repository.TontineDeliveryRepository;
import com.optimize.elykia.core.repository.TontineMemberRepository;
import com.optimize.elykia.core.repository.TontineSessionRepository;
import com.optimize.elykia.core.repository.TontineStockRepository;
import com.optimize.elykia.core.service.accounting.AccountingDayService;
import com.optimize.elykia.core.service.sale.CreditTimelineService;
import com.optimize.elykia.core.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * Remise tontine, vente comptant, annulation et recréation sur Postgres.
 * Le nom se termine par Test : Surefire l'exécute (un nom en *IT ne l'est pas).
 */
@SpringBootTest
@ActiveProfiles("test")
class TontineHandoverDailyReportTest extends IntegrationTestSupport {

    private static final String COMMERCIAL = "COM-HANDOVER-RPT";

    @Autowired private TontineDeliveryService deliveryService;
    @Autowired private TontineService tontineService;
    @Autowired private TontineDeliveredCancellationService cancellationService;
    @Autowired private CreditTimelineService creditTimelineService;
    @Autowired private AccountingDayService accountingDayService;
    @Autowired private ClientRepository clientRepository;
    @Autowired private ArticlesRepository articlesRepository;
    @Autowired private TontineSessionRepository sessionRepository;
    @Autowired private TontineMemberRepository memberRepository;
    @Autowired private TontineDeliveryRepository deliveryRepository;
    @Autowired private TontineStockRepository stockRepository;
    @Autowired private CreditRepository creditRepository;
    @Autowired private CreditTimelineRepository timelineRepository;
    @Autowired private DailyCommercialReportRepository reportRepository;
    @Autowired private DailyOperationLogRepository operationLogRepository;
    @Autowired private ParameterRepository parameterRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbc;

    @MockBean private UserService userService;
    @MockBean private User currentUser;

    @Test
    void handoverDoesNotCountAsRecovery_cashSaleDoes_cancelDoesNotSubtract_thenANewHandoverWorks() {
        ensureSocietyShareVersionV2();
        lenient().when(userService.getCurrentUser()).thenReturn(currentUser);
        lenient().when(currentUser.getUsername()).thenReturn(COMMERCIAL);
        lenient().when(currentUser.is(anyString())).thenReturn(false);
        lenient().when(currentUser.is("ADMIN")).thenReturn(true);
        accountingDayService.ensureAccountingReadyForOperations();
        installOpenDeliveryConstraint();

        Client client = persistClient("client.handover.report");
        TontineSession session = closedSession();
        TontineMember member = persistMember(session, client);
        Articles article = persistArticle("HANDOVER-RPT-" + System.nanoTime());
        persistStock(article, 1);

        var created = deliveryService.createDelivery(
                order(member.getId(), article.getId(), "LIV-RPT-" + System.nanoTime(), 5_000.0));
        entityManager.clear();
        double orderAmount = deliveryRepository.findById(created.getId()).orElseThrow().getTotalAmount();

        TontineCollectionDto collection = collection(member.getId(), "COL-RPT-" + System.nanoTime(), orderAmount);
        collection.setIsDeliveryCollection(true);
        collection.setDeliveryId(created.getId());
        tontineService.recordCollection(collection);
        entityManager.clear();

        deliveryService.deliverDelivery(created.getId());
        entityManager.clear();

        DailyCommercialReport afterHandover = report(COMMERCIAL);
        assertEquals(0, afterHandover.getCollectionsCount());
        assertEquals(0.0, afterHandover.getCollectionsAmount());
        assertEquals(1, afterHandover.getTontineCollectionsCount());
        assertEquals(orderAmount, afterHandover.getTontineCollectionsAmount());
        assertEquals(1, afterHandover.getTontineDeliveriesCount());
        assertEquals(orderAmount, afterHandover.getTontineDeliveriesAmount());
        assertEquals(orderAmount, afterHandover.getTotalAmountToDeposit());
        assertTrue(logs(COMMERCIAL, OperationType.CREDIT_COLLECTION).isEmpty());
        assertEquals(1, logs(COMMERCIAL, OperationType.TONTINE_COLLECTION).size());
        assertEquals(1, logs(COMMERCIAL, OperationType.TONTINE_DELIVERY).size());

        Credit sale = creditRepository.findAll().stream()
                .filter(credit -> credit.getClient() != null && client.getId().equals(credit.getClient().getId()))
                .filter(credit -> credit.getType() == OperationType.TONTINE)
                .findFirst()
                .orElseThrow();
        assertEquals(CreditStatus.SETTLED, sale.getStatus());
        assertEquals(0.0, sale.getTotalAmountRemaining());
        List<CreditTimeline> saleLines = timelineRepository.findByCredit_idAndState(sale.getId(), State.ENABLED);
        assertEquals(1, saleLines.size());
        String saleRecovery = saleLines.get(0).getReference();
        assertNotNull(saleRecovery);

        List<CreditTimelineMobileDto> phoneFeed = timelineRepository.findMobileDtosByCollectorAndDateRange(
                COMMERCIAL, LocalDateTime.now().minusDays(1), LocalDateTime.now().plusMinutes(1));
        assertTrue(phoneFeed.stream().noneMatch(row -> saleRecovery.equals(row.getReference())));

        Credit cashSale = persistCashSale(client);
        CreditTimelineDto cashRecovery = new CreditTimelineDto();
        cashRecovery.setCreditId(cashSale.getId());
        cashRecovery.setCollector(COMMERCIAL);
        cashRecovery.setAmount(500.0);
        cashRecovery.setNormalStake(false);
        creditTimelineService.recordInitialSaleRecovery(cashSale, cashRecovery);
        entityManager.clear();

        DailyCommercialReport afterCash = report(COMMERCIAL);
        assertEquals(1, afterCash.getCollectionsCount());
        assertEquals(500.0, afterCash.getCollectionsAmount());
        assertEquals(orderAmount + 500.0, afterCash.getTotalAmountToDeposit());
        assertEquals(1, afterCash.getTontineDeliveriesCount());
        assertEquals(1, logs(COMMERCIAL, OperationType.CREDIT_COLLECTION).size());
        assertTrue(timelineRepository.findMobileDtosByCollectorAndDateRange(
                        COMMERCIAL, LocalDateTime.now().minusDays(1), LocalDateTime.now().plusMinutes(1))
                .stream().anyMatch(row -> row.getAmount() != null && row.getAmount() == 500.0));

        cancellationService.cancel(created.getId(), "Mauvais panier");
        entityManager.clear();

        DailyCommercialReport afterCancel = report(COMMERCIAL);
        assertEquals(1, afterCancel.getCollectionsCount());
        assertEquals(500.0, afterCancel.getCollectionsAmount());
        assertEquals(orderAmount + 500.0, afterCancel.getTotalAmountToDeposit());
        assertEquals(0, afterCancel.getTontineDeliveriesCount());
        assertEquals(0.0, afterCancel.getTontineDeliveriesAmount());
        assertEquals(orderAmount, afterCancel.getTontineCollectionsAmount());
        assertTrue(logs(COMMERCIAL, OperationType.CREDIT_COLLECTION_CANCEL).isEmpty());
        assertEquals(TontineDeliveryOrderStatus.CANCELLED,
                deliveryRepository.findById(created.getId()).orElseThrow().getOrderStatus());
        assertEquals(CreditStatus.CANCELLED, creditRepository.findById(sale.getId()).orElseThrow().getStatus());
        assertEquals(State.DELETED, timelineRepository.findById(saleLines.get(0).getId()).orElseThrow().getState());
        assertEquals(1, stockRepository.findById(
                stockRepository.findAll().stream()
                        .filter(stock -> article.getId().equals(stock.getArticleId()))
                        .findFirst().orElseThrow().getId()).orElseThrow().getAvailableQuantity());

        var recreated = deliveryService.createDelivery(
                order(member.getId(), article.getId(), "LIV-RPT-NEXT-" + System.nanoTime(), orderAmount));
        deliveryService.deliverDelivery(recreated.getId());
        entityManager.clear();

        DailyCommercialReport afterSecond = report(COMMERCIAL);
        assertEquals(1, afterSecond.getCollectionsCount());
        assertEquals(500.0, afterSecond.getCollectionsAmount());
        assertEquals(orderAmount + 500.0, afterSecond.getTotalAmountToDeposit());
        assertEquals(1, afterSecond.getTontineDeliveriesCount());
        assertEquals(orderAmount, afterSecond.getTontineDeliveriesAmount());
        assertEquals(1, logs(COMMERCIAL, OperationType.CREDIT_COLLECTION).size());
        Credit secondSale = creditRepository.findAll().stream()
                .filter(credit -> credit.getType() == OperationType.TONTINE)
                .filter(credit -> credit.getStatus() == CreditStatus.SETTLED)
                .filter(credit -> credit.getClient() != null && client.getId().equals(credit.getClient().getId()))
                .findFirst()
                .orElseThrow();
        assertEquals(1, timelineRepository.findByCredit_idAndState(secondSale.getId(), State.ENABLED).size());
        assertEquals(TontineMemberDeliveryStatus.DELIVERED,
                memberRepository.findById(member.getId()).orElseThrow().getDeliveryStatus());
    }

    @Test
    void preparedCorrectionReversesFalseHandoverCollectionsOnceAndLeavesTheSale() {
        installOperationTypeCheck();
        jdbc.update("DELETE FROM daily_operation_log WHERE id = 98284");
        jdbc.update("""
                INSERT INTO daily_operation_log (
                    id, reg_user_id, date_reg, visibility, amount, commercial_username, date,
                    description, reference, "timestamp", type,
                    reliquat_generated_amount, reliquat_used_amount)
                VALUES (98284, 'TEST', TIMESTAMP '2026-12-17 11:16:23', 'ENABLED', 1, 'COM011',
                        DATE '2026-12-17', 'autre', 'Recouvrement', TIMESTAMP '2026-12-17 11:16:23',
                        'CREDIT_COLLECTION', 0, 0)
                """);
        DataIntegrityViolationException refused = assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("""
                        INSERT INTO daily_operation_log (
                            reg_user_id, date_reg, visibility, amount, commercial_username, date,
                            description, reference, "timestamp", type)
                        VALUES ('TEST', now(), 'ENABLED', 1, 'COM011', CURRENT_DATE,
                                'type interdit', 'x', now(), 'NOT_A_REAL_TYPE')
                        """));
        assertTrue(refused.getMessage().contains("daily_operation_log_type_check")
                || String.valueOf(refused.getCause()).contains("daily_operation_log_type_check"));

        RuntimeException mismatch = assertThrows(RuntimeException.class, this::runPreparedCorrection);
        assertTrue(mismatch.getMessage().contains("98284"), mismatch.getMessage());
        jdbc.update("DELETE FROM daily_operation_log WHERE id = 98284");

        Client client = persistClient("client.false.collection");
        Credit tontineSale = persistSale(client, OperationType.TONTINE, CreditStatus.SETTLED, "TC2629843320");
        CreditTimeline tontineLine = persistTimeline(tontineSale, "REC-202612-19c0182f", 9050.0);
        Credit realCredit = persistSale(client, OperationType.CREDIT, CreditStatus.INPROGRESS, "CR-KEEP-1");
        persistTimeline(realCredit, "REC-KEEP-1", 100.0);
        Credit otherSale = persistSale(client, OperationType.TONTINE, CreditStatus.SETTLED, "T-OTHER-1");
        persistTimeline(otherSale, "REC-OTHER-1", 300.0);

        jdbc.update("""
                INSERT INTO daily_commercial_report (
                    id, reg_user_id, date_reg, visibility, date, commercial_username,
                    collections_count, collections_amount, total_amount_to_deposit,
                    tontine_collections_count, tontine_collections_amount,
                    tontine_deliveries_count, tontine_deliveries_amount,
                    total_reliquat_generated_amount, total_reliquat_used_amount)
                VALUES (2346, 'TEST', now(), 'ENABLED', DATE '2026-12-17', 'COM011',
                        1, 9050, 10450, 4, 1400, 1, 9050, 0, 0)
                """);
        jdbc.update("""
                INSERT INTO daily_operation_log (
                    id, reg_user_id, date_reg, visibility, amount, commercial_username, date,
                    description, reference, "timestamp", type,
                    reliquat_generated_amount, reliquat_used_amount)
                VALUES (98284, 'TEST', TIMESTAMP '2026-12-17 11:16:23', 'ENABLED', 9050, 'COM011',
                        DATE '2026-12-17',
                        'Recouvrement crédit (Ref: TC2629843320 | Client : KAFUI KAFUI, Rec: REC-202612-19c0182f)',
                        'Recouvrement', TIMESTAMP '2026-12-17 11:16:23', 'CREDIT_COLLECTION', 0, 0)
                """);
        insertReport("COMOTHER", LocalDate.of(2026, 12, 17), 1, 300.0, 300.0, 0, 0.0, 1, 300.0);
        insertLog("COMOTHER", LocalDate.of(2026, 12, 17), OperationType.CREDIT_COLLECTION, 300.0,
                "Recouvrement crédit (Ref: T-OTHER-1 | Client : Autre, Rec: REC-OTHER-1)");
        insertReport("COMKEEP", LocalDate.of(2026, 12, 17), 1, 100.0, 100.0, 0, 0.0, 0, 0.0);
        insertLog("COMKEEP", LocalDate.of(2026, 12, 17), OperationType.CREDIT_COLLECTION, 100.0,
                "Recouvrement crédit (Ref: CR-KEEP-1 | Client : Vrai, Rec: REC-KEEP-1)");

        Credit fridose = persistSale(client, OperationType.TONTINE, CreditStatus.SETTLED, "TC2625479289");
        persistTimeline(fridose, "REC-COM015-24000", 24_000.0);
        Credit mohamed = persistSale(client, OperationType.TONTINE, CreditStatus.SETTLED, "TC2625467176");
        persistTimeline(mohamed, "REC-COM015-4800", 4_800.0);
        Credit venavino = persistSale(client, OperationType.CREDIT, CreditStatus.SETTLED, "DIST-013-C28AFD");
        persistTimeline(venavino, "REC-VENAVINO-1000", 1_000.0);
        jdbc.update("""
                INSERT INTO daily_commercial_report (
                    id, reg_user_id, date_reg, visibility, date, commercial_username,
                    collections_count, collections_amount, total_amount_to_deposit,
                    tontine_collections_count, tontine_collections_amount,
                    tontine_deliveries_count, tontine_deliveries_amount,
                    total_reliquat_generated_amount, total_reliquat_used_amount)
                VALUES (2279, 'TEST', now(), 'ENABLED', DATE '2026-12-08', 'COM015',
                        3, 29800, 38325, 3, 8525, 2, 28800, 0, 0)
                """);
        insertKnownLog(95179, "COM015", LocalDate.of(2026, 12, 8), OperationType.TONTINE_DELIVERY, 24_000.0,
                "Livraison tontine (Client: FRIDOSE OGOUNDOLE)");
        insertKnownLog(95180, "COM015", LocalDate.of(2026, 12, 8), OperationType.CREDIT_COLLECTION, 24_000.0,
                "Recouvrement crédit (Ref: TC2625479289 | Client : FRIDOSE OGOUNDOLE, Rec: REC-COM015-24000)");
        insertKnownLog(95181, "COM015", LocalDate.of(2026, 12, 8), OperationType.TONTINE_DELIVERY, 4_800.0,
                "Livraison tontine (Client: MOHAMED OGOUNDOLE)");
        insertKnownLog(95182, "COM015", LocalDate.of(2026, 12, 8), OperationType.CREDIT_COLLECTION, 4_800.0,
                "Recouvrement crédit (Ref: TC2625467176 | Client : MOHAMED OGOUNDOLE, Rec: REC-COM015-4800)");
        insertKnownLog(95368, "COM015", LocalDate.of(2026, 12, 8), OperationType.CREDIT_COLLECTION, 1_000.0,
                "Recouvrement crédit (Ref: DIST-013-C28AFD | Client : VENAVINO PAGALA, Rec: REC-VENAVINO-1000)");

        String statusBefore = tontineSale.getStatus().name();
        runPreparedCorrection();

        entityManager.clear();
        assertEquals(statusBefore, creditRepository.findById(tontineSale.getId()).orElseThrow().getStatus().name());
        assertEquals(State.ENABLED, timelineRepository.findById(tontineLine.getId()).orElseThrow().getState());
        assertEquals(9050.0, timelineRepository.findById(tontineLine.getId()).orElseThrow().getAmount());

        DailyCommercialReport com011 = reportRepository.findById(2346L).orElseThrow();
        assertEquals(0, com011.getCollectionsCount());
        assertEquals(0.0, com011.getCollectionsAmount());
        assertEquals(1400.0, com011.getTotalAmountToDeposit());
        assertEquals(4, com011.getTontineCollectionsCount());
        assertEquals(1400.0, com011.getTontineCollectionsAmount());
        assertEquals(1, com011.getTontineDeliveriesCount());
        assertEquals(9050.0, com011.getTontineDeliveriesAmount());
        assertEquals("CREDIT_COLLECTION", jdbc.queryForObject(
                "SELECT type FROM daily_operation_log WHERE id = 98284", String.class));
        assertEquals(1, countCancels("REC-202612-19c0182f"));

        DailyCommercialReport other = reportRepository
                .findByDateAndCommercialUsername(LocalDate.of(2026, 12, 17), "COMOTHER").orElseThrow();
        assertEquals(0, other.getCollectionsCount());
        assertEquals(0.0, other.getTotalAmountToDeposit());
        assertEquals(1, other.getTontineDeliveriesCount());
        assertEquals(300.0, other.getTontineDeliveriesAmount());
        assertEquals(1, countCancels("REC-OTHER-1"));

        DailyCommercialReport kept = reportRepository
                .findByDateAndCommercialUsername(LocalDate.of(2026, 12, 17), "COMKEEP").orElseThrow();
        assertEquals(1, kept.getCollectionsCount());
        assertEquals(100.0, kept.getCollectionsAmount());
        assertEquals(100.0, kept.getTotalAmountToDeposit());
        assertEquals(0, countCancels("REC-KEEP-1"));

        DailyCommercialReport com015 = reportRepository.findById(2279L).orElseThrow();
        assertEquals(1, com015.getCollectionsCount());
        assertEquals(1_000.0, com015.getCollectionsAmount());
        assertEquals(9_525.0, com015.getTotalAmountToDeposit());
        assertEquals(3, com015.getTontineCollectionsCount());
        assertEquals(8_525.0, com015.getTontineCollectionsAmount());
        assertEquals(2, com015.getTontineDeliveriesCount());
        assertEquals(28_800.0, com015.getTontineDeliveriesAmount());
        assertEquals(1, countCancels("REC-COM015-24000"));
        assertEquals(1, countCancels("REC-COM015-4800"));
        assertEquals(0, countCancels("REC-VENAVINO-1000"));
        assertEquals("CREDIT_COLLECTION", jdbc.queryForObject(
                "SELECT type FROM daily_operation_log WHERE id = 95368", String.class));
        assertEquals(1_000.0, jdbc.queryForObject(
                "SELECT amount FROM daily_operation_log WHERE id = 95368", Double.class));
        assertEquals("TONTINE_DELIVERY", jdbc.queryForObject(
                "SELECT type FROM daily_operation_log WHERE id = 95179", String.class));
        assertEquals("TONTINE_DELIVERY", jdbc.queryForObject(
                "SELECT type FROM daily_operation_log WHERE id = 95181", String.class));
        assertEquals(CreditStatus.SETTLED, creditRepository.findById(fridose.getId()).orElseThrow().getStatus());
        assertEquals(CreditStatus.SETTLED, creditRepository.findById(mohamed.getId()).orElseThrow().getStatus());
        assertEquals(CreditStatus.SETTLED, creditRepository.findById(venavino.getId()).orElseThrow().getStatus());

        runPreparedCorrection();
        assertEquals(1, countCancels("REC-COM015-24000"));
        assertEquals(1, countCancels("REC-COM015-4800"));
        assertEquals(0, countCancels("REC-VENAVINO-1000"));
        assertEquals(1_000.0, reportRepository.findById(2279L).orElseThrow().getCollectionsAmount());
        assertEquals(1, countCancels("REC-202612-19c0182f"));
        assertEquals(1, countCancels("REC-OTHER-1"));
        assertEquals(0.0, reportRepository.findById(2346L).orElseThrow().getCollectionsAmount());
        alignSequences();
    }

    private void runPreparedCorrection() {
        try (var in = getClass().getClassLoader().getResourceAsStream(
                "db/business/fix_tontine_handover_false_credit_collection.sql")) {
            assertNotNull(in, "Script de correctif absent du classpath");
            jdbc.execute(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (DataIntegrityViolationException | java.io.UncheckedIOException exception) {
            throw exception;
        } catch (java.io.IOException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private int countCancels(String recoveryReference) {
        Integer count = jdbc.queryForObject("""
                SELECT count(*) FROM daily_operation_log
                 WHERE type = 'CREDIT_COLLECTION_CANCEL'
                   AND visibility = 'ENABLED'
                   AND position(? IN description) > 0
                """, Integer.class, "Rec: " + recoveryReference + ")");
        return count == null ? 0 : count;
    }

    private void installOpenDeliveryConstraint() {
        jdbc.execute("""
                CREATE UNIQUE INDEX IF NOT EXISTS uk_tontine_delivery_open_member
                    ON tontine_delivery (tontine_member_id)
                    WHERE order_status = 'OPEN'
                """);
    }

    private void installOperationTypeCheck() {
        jdbc.execute("ALTER TABLE daily_operation_log DROP CONSTRAINT IF EXISTS daily_operation_log_type_check");
        jdbc.execute("""
                ALTER TABLE daily_operation_log
                    ADD CONSTRAINT daily_operation_log_type_check
                    CHECK (type IN (
                        'CREDIT_COLLECTION', 'CREDIT_COLLECTION_CANCEL',
                        'TONTINE_COLLECTION', 'TONTINE_COLLECTION_CANCEL',
                        'ORDER', 'NEW_ACCOUNT', 'CASH_DEPOSIT', 'STOCK_RETURN', 'STOCK_REQUEST',
                        'CASH_DEPOSIT_CANCEL', 'STOCK_TONTINE_REQUEST', 'STOCK_TONTINE_RETURN',
                        'TONTINE_DELIVERY', 'CREDIT_SALES', 'CREDIT_SALE_CANCEL', 'NEW_CLIENT',
                        'TONTINE_MEMBER_ENROLLMENT', 'SURPLUS_REALLOCATION',
                        'CREDIT', 'TONTINE', 'CASH',
                        'ADHESION_PERSONAL', 'ADHESION_BUSINESS', 'ADHESION_EVENT', 'ADHESION_TOP_UP'
                    ))
                """);
    }

    private void alignSequences() {
        jdbc.execute("""
                SELECT setval(pg_get_serial_sequence('daily_operation_log', 'id'),
                              GREATEST((SELECT COALESCE(MAX(id), 1) FROM daily_operation_log), 1))
                """);
        jdbc.execute("""
                SELECT setval(pg_get_serial_sequence('daily_commercial_report', 'id'),
                              GREATEST((SELECT COALESCE(MAX(id), 1) FROM daily_commercial_report), 1))
                """);
    }

    private void insertReport(String commercial, LocalDate date, int collectionsCount, double collectionsAmount,
                              double deposit, int tontineCount, double tontineAmount,
                              int deliveriesCount, double deliveriesAmount) {
        jdbc.update("""
                INSERT INTO daily_commercial_report (
                    reg_user_id, date_reg, visibility, date, commercial_username,
                    collections_count, collections_amount, total_amount_to_deposit,
                    tontine_collections_count, tontine_collections_amount,
                    tontine_deliveries_count, tontine_deliveries_amount,
                    total_reliquat_generated_amount, total_reliquat_used_amount)
                VALUES ('TEST', now(), 'ENABLED', ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 0)
                """, date, commercial, collectionsCount, collectionsAmount, deposit,
                tontineCount, tontineAmount, deliveriesCount, deliveriesAmount);
    }

    private void insertKnownLog(long id, String commercial, LocalDate date, OperationType type,
                                double amount, String description) {
        jdbc.update("""
                INSERT INTO daily_operation_log (
                    id, reg_user_id, date_reg, visibility, amount, commercial_username, date,
                    description, reference, "timestamp", type,
                    reliquat_generated_amount, reliquat_used_amount)
                VALUES (?, 'TEST', now(), 'ENABLED', ?, ?, ?, ?, 'Recouvrement',
                        TIMESTAMP '2026-12-08 12:36:00', ?, 0, 0)
                """, id, amount, commercial, date, description, type.name());
    }

    private void insertLog(String commercial, LocalDate date, OperationType type, double amount, String description) {
        jdbc.update("""
                INSERT INTO daily_operation_log (
                    reg_user_id, date_reg, visibility, amount, commercial_username, date,
                    description, reference, "timestamp", type,
                    reliquat_generated_amount, reliquat_used_amount)
                VALUES ('TEST', now(), 'ENABLED', ?, ?, ?, ?, 'Recouvrement', now(), ?, 0, 0)
                """, amount, commercial, date, description, type.name());
    }

    private DailyCommercialReport report(String commercial) {
        return reportRepository.findByDateAndCommercialUsername(LocalDate.now(), commercial).orElseThrow();
    }

    private List<DailyOperationLog> logs(String commercial, OperationType type) {
        return operationLogRepository.findByDateAndCommercialUsername(LocalDate.now(), commercial).stream()
                .filter(log -> log.getType() == type)
                .toList();
    }

    private Credit persistCashSale(Client client) {
        Credit credit = new Credit();
        credit.setType(OperationType.CASH);
        credit.setStatus(CreditStatus.VALIDATED);
        credit.setReference("CSH-RPT-" + System.nanoTime());
        credit.setCollector(COMMERCIAL);
        credit.setClient(client);
        credit.setClientType(ClientType.CLIENT);
        credit.setTotalAmount(500.0);
        credit.setTotalAmountPaid(500.0);
        credit.setTotalAmountRemaining(0.0);
        credit.setDailyStake(500.0);
        credit.setPendingWarehouseDelivery(true);
        credit.setCarnetVerified(false);
        credit.setBeginDate(LocalDate.now());
        credit.setExpectedEndDate(LocalDate.now());
        return creditRepository.saveAndFlush(credit);
    }

    private Credit persistSale(Client client, OperationType type, CreditStatus status, String reference) {
        Credit credit = new Credit();
        credit.setType(type);
        credit.setStatus(status);
        credit.setReference(reference);
        credit.setCollector("COM011");
        credit.setClient(client);
        credit.setClientType(ClientType.CLIENT);
        credit.setTotalAmount(9050.0);
        credit.setTotalAmountPaid(9050.0);
        credit.setTotalAmountRemaining(0.0);
        credit.setDailyStake(9050.0);
        credit.setPendingWarehouseDelivery(false);
        credit.setCarnetVerified(false);
        credit.setBeginDate(LocalDate.of(2026, 12, 17));
        credit.setExpectedEndDate(LocalDate.of(2026, 12, 17));
        return creditRepository.saveAndFlush(credit);
    }

    private CreditTimeline persistTimeline(Credit credit, String reference, double amount) {
        CreditTimeline timeline = new CreditTimeline();
        timeline.setCredit(credit);
        timeline.setReference(reference);
        timeline.setAmount(amount);
        timeline.setCollector(credit.getCollector());
        timeline.setNormalStake(false);
        timeline.setAccountingDate(LocalDate.of(2026, 12, 17));
        timeline.setReliquatGeneratedAmount(0.0);
        timeline.setReliquatUsedAmount(0.0);
        return timelineRepository.saveAndFlush(timeline);
    }

    private void ensureSocietyShareVersionV2() {
        parameterRepository.findByKey(TontineParameterConstant.SOCIETY_SHARE_VERSION)
                .ifPresentOrElse(existing -> {
                    existing.setValue(TontineParameterConstant.SOCIETY_SHARE_VERSION_V2);
                    parameterRepository.saveAndFlush(existing);
                }, () -> {
                    Parameter parameter = new Parameter();
                    parameter.setKey(TontineParameterConstant.SOCIETY_SHARE_VERSION);
                    parameter.setValue(TontineParameterConstant.SOCIETY_SHARE_VERSION_V2);
                    parameter.setDescription("V2 for handover report test");
                    parameterRepository.saveAndFlush(parameter);
                });
    }

    private TontineSession closedSession() {
        int year = LocalDate.now().getYear();
        TontineSession session = sessionRepository.findByYear(year).orElseGet(() -> {
            TontineSession created = new TontineSession();
            created.setYear(year);
            created.setStartDate(LocalDate.of(year, 1, 1));
            created.setEndDate(LocalDate.of(year, 12, 31));
            created.setStatus(TontineSessionStatus.CLOSED);
            created.setTotalRevenue(0.0);
            return created;
        });
        session.setStatus(TontineSessionStatus.CLOSED);
        return sessionRepository.saveAndFlush(session);
    }

    private Client persistClient(String code) {
        Client client = new Client();
        client.setFirstname("KAFUI");
        client.setLastname("KAFUI");
        client.setCode(code);
        client.setPhone("0700000456");
        client.setCollector(COMMERCIAL);
        client.setTontineCollector(COMMERCIAL);
        client.setClientType(ClientType.CLIENT);
        return clientRepository.saveAndFlush(client);
    }

    private TontineMember persistMember(TontineSession session, Client client) {
        TontineMember member = new TontineMember();
        member.setTontineSession(session);
        member.setClient(client);
        member.setRegistrationDate(LocalDateTime.of(session.getStartDate(), java.time.LocalTime.NOON));
        member.setFrequency(TontineMemberFrequency.DAILY);
        member.setAmount(1_000.0);
        member.setTotalContribution(0.0);
        member.setSocietyShare(0.0);
        member.setAvailableContribution(0.0);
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

    private Articles persistArticle(String name) {
        Articles article = new Articles();
        article.setName(name);
        article.setType("PACK");
        article.setMarque("Elykia");
        article.setModel("HANDOVER");
        article.setStockQuantity(10);
        article.setPurchasePrice(100.0);
        article.setSellingPrice(5_000.0);
        article.setCreditSalePrice(5_000.0);
        return articlesRepository.saveAndFlush(article);
    }

    private void persistStock(Articles article, int quantity) {
        TontineStock stock = new TontineStock();
        stock.setCommercial(COMMERCIAL);
        stock.setArticleId(article.getId());
        stock.setArticleName(article.getCommercialName());
        stock.setYear(LocalDate.now().getYear());
        stock.setTotalQuantity(quantity);
        stock.setAvailableQuantity(quantity);
        stock.setDistributedQuantity(0);
        stock.setQuantityReturned(0);
        stock.setUnitPrice(5_000.0);
        stock.setWeightedAverageUnitPrice(5_000.0);
        stockRepository.saveAndFlush(stock);
    }

    private CreateDeliveryDto order(Long memberId, Long articleId, String reference, double unitPrice) {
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

    private TontineCollectionDto collection(Long memberId, String reference, double amount) {
        TontineCollectionDto dto = new TontineCollectionDto();
        dto.setMemberId(memberId);
        dto.setAmount(amount);
        dto.setReference(reference);
        dto.setConfirmedAmount(amount);
        dto.setOperationConsentCode("consent-" + reference);
        dto.setSyncConsentCode("sync-" + reference);
        return dto;
    }
}
