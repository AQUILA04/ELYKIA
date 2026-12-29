package com.optimize.elykia.integration;

import com.optimize.elykia.sale.application.CreditService;
import com.optimize.elykia.sale.application.CreditTimelineService;
import com.optimize.elykia.client.entity.Account;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.enumeration.AccountStatus;
import com.optimize.elykia.client.enumeration.ClientType;
import com.optimize.elykia.client.repository.AccountRepository;
import com.optimize.elykia.client.repository.ClientRepository;
import com.optimize.elykia.sale.web.dto.CollectorDailyStakeDto;
import com.optimize.elykia.sale.web.dto.CreditRespDto;
import com.optimize.elykia.sale.web.dto.DefaultDailyStakeUnitDto;
import com.optimize.elykia.sale.web.dto.DistributeArticleDto;
import com.optimize.elykia.sale.web.dto.SpecialDailyStakeResponseDto;
import com.optimize.elykia.inventory.web.dto.StockEntry;
import com.optimize.elykia.inventory.web.dto.StockEntryDto;
import com.optimize.elykia.finance.domain.DailyAccounting;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.sale.domain.Credit;
import com.optimize.elykia.sale.domain.CreditTimeline;
import com.optimize.elykia.finance.domain.AccountingDayStatus;
import com.optimize.elykia.sale.domain.CreditStatus;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import com.optimize.elykia.sale.infrastructure.persistence.CreditTimelineRepository;
import com.optimize.elykia.finance.application.DailyAccountingService;
import com.optimize.elykia.customer.application.AdhesionService;
import com.optimize.elykia.commercialstock.api.CommercialStockFacade;
import com.optimize.elykia.commercialstock.api.CommercialStockMovementType;
import com.optimize.elykia.commercialstock.api.CommercialStockMovementView;
import com.optimize.elykia.commercialstock.api.CommercialStockReferenceType;
import com.optimize.elykia.commercialstock.api.StockActivityType;
import com.optimize.elykia.commercialstock.api.StockInCommand;
import com.optimize.elykia.organization.domain.Agency;
import com.optimize.elykia.organization.infrastructure.persistence.AgencyRepository;
import com.optimize.common.entities.enums.State;
import com.optimize.common.securities.models.UserAccount;
import com.optimize.common.securities.models.UserProfil;
import com.optimize.common.securities.repository.UserAccountRepository;
import com.optimize.common.securities.repository.UserProfilRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
class CreditPaymentAccountingIntegrationTest extends IntegrationTestSupport {

    /** {@code uacc.accuser} est limité à 20 caractères. */
    private static final String COLLECTOR = "credit.chain.com";
    private static final String CREDIT_REFERENCE = "CR-CHAIN-INT-001";
    private static final String RECOVERY_REFERENCE = "REC-CHAIN-INT-001";

    @Autowired private CreditService creditService;
    @Autowired private CreditTimelineService creditTimelineService;
    @Autowired private DailyAccountingService dailyAccountingService;
    @Autowired private ArticlesRepository articlesRepository;
    @Autowired private ClientRepository clientRepository;
    @Autowired private AccountRepository accountRepository;
    @Autowired private AdhesionService adhesionService;
    @Autowired private CreditRepository creditRepository;
    @Autowired private CreditTimelineRepository timelineRepository;
    @Autowired private CommercialStockFacade commercialStockFacade;
    @Autowired private AgencyRepository agencyRepository;
    @Autowired private UserAccountRepository userAccountRepository;
    @Autowired private UserProfilRepository userProfilRepository;
    @Autowired private EntityManager entityManager;

    @Test
    void distributeCredit_thenCollectAndCloseAccounting_persistsOneConsistentBusinessChain() {
        // Given: a client and a continuous commercial stock position holding four units available for credit sale.
        LocalDate accountingDate = LocalDate.now();
        dailyAccountingService.ensureCurrentRecordForDate(accountingDate);
        double baselineCollected = amountOrZero(timelineRepository.sumAmountByDate(
                accountingDate.atStartOfDay(), accountingDate.atTime(23, 59, 59)));
        Articles article = persistArticle("CREDIT-CHAIN-ARTICLE", 10, 800.0, 1_500.0);
        Agency agency = persistAgency();
        persistCommercial(agency.getId());
        Client client = persistClient("client.credit.chain", agency.getId());
        openActivePersonalAdhesion(client);
        stockInCommercial(article, 4, 1_500.0, 800.0);
        DistributeArticleDto distribution = distribution(client.getId(), article.getId(), 2, CREDIT_REFERENCE);

        // When: the commercial distributes two units on credit, records the same mobile recovery twice, then closes the day.
        CreditRespDto created = creditService.distributeArticlesV2(distribution);
        assertSyncSucceeded(creditTimelineService.defaultDailyStakeByCollector(sync(created.id(), RECOVERY_REFERENCE)));
        assertSyncSucceeded(creditTimelineService.defaultDailyStakeByCollector(sync(created.id(), RECOVERY_REFERENCE)));
        DailyAccounting closed = dailyAccountingService.closeDailyAccounting(accountingDate);
        entityManager.clear();

        // Then: the warehouse article is untouched because this sale consumes the already delivered commercial stock.
        Articles persistedArticle = articlesRepository.findById(article.getId()).orElseThrow();
        assertEquals(10, persistedArticle.getStockQuantity());

        // Then: the credit has deterministic financial terms and remains active after one real daily payment.
        Credit credit = creditRepository.findById(created.id()).orElseThrow();
        assertEquals(CREDIT_REFERENCE, credit.getReference());
        assertEquals(CreditStatus.INPROGRESS, credit.getStatus());
        assertEquals(3_000.0, credit.getTotalAmount());
        assertEquals(1_600.0, credit.getTotalPurchase());
        assertEquals(200.0, credit.getDailyStake());
        assertEquals(200.0, credit.getTotalAmountPaid());
        assertEquals(2_800.0, credit.getTotalAmountRemaining());
        assertEquals(COLLECTOR, credit.getCollector());
        assertEquals(agency.getId(), credit.getAgencyId());
        assertEquals(client.getId(), credit.getClient().getId());

        // Then: exactly one recovery timeline is persisted despite replay, and it belongs to the current accounting day.
        List<CreditTimeline> timelines = timelineRepository.findByCredit_id(credit.getId());
        assertEquals(1, timelines.size());
        CreditTimeline timeline = timelineRepository.findByReference(RECOVERY_REFERENCE).orElseThrow();
        assertEquals(credit.getId(), timeline.getCredit().getId());
        assertEquals(COLLECTOR, timeline.getCollector());
        assertEquals(200.0, timeline.getAmount());
        assertEquals(0.0, timeline.getReliquatGeneratedAmount());
        assertEquals(0.0, timeline.getReliquatUsedAmount());
        assertEquals(null, timeline.getDailyAccountancy());

        // Then: the continuous commercial stock ledger records the exact FIFO credit-sale variation.
        assertEquals(2, commercialStockFacade.availableQuantity(COLLECTOR, article.getId(), StockActivityType.CREDIT));
        CommercialStockMovementView commercialMovement = commercialStockFacade
                .getMovements(COLLECTOR, article.getId(), StockActivityType.CREDIT,
                        CommercialStockMovementType.CREDIT_SALE, accountingDate, accountingDate, 10)
                .stream()
                .filter(movement -> credit.getId().equals(movement.referenceId()))
                .findFirst()
                .orElseThrow();
        assertEquals(CommercialStockReferenceType.CREDIT, commercialMovement.referenceType());
        assertEquals(CREDIT_REFERENCE, commercialMovement.referenceCode());
        assertEquals(-2, commercialMovement.deltaQuantity());
        assertEquals(4, commercialMovement.quantityBefore());
        assertEquals(2, commercialMovement.quantityAfter());
        assertEquals(800.0, commercialMovement.unitPurchaseCost());
        assertEquals(1_500.0, commercialMovement.unitSalePrice());
        assertEquals(1_400.0, commercialMovement.marginAmount());

        // Then: closing totals only the persisted, idempotent payment once.
        assertNotNull(closed);
        DailyAccounting persistedDay = dailyAccountingService.getByAccountingDate(accountingDate);
        assertEquals(AccountingDayStatus.OLD, persistedDay.getStatus());
        assertEquals(baselineCollected + 200.0, persistedDay.getTotalAmount());
    }

    private double amountOrZero(Double amount) {
        return amount != null ? amount : 0.0;
    }

    private static void assertSyncSucceeded(SpecialDailyStakeResponseDto response) {
        assertNotNull(response);
        assertTrue(response.getFailedRecoveries() == null || response.getFailedRecoveries().isEmpty(),
                () -> "Synchro refusée : " + response.getFailedRecoveries());
        assertTrue(response.getSuccessRecoveryIds() != null
                        && response.getSuccessRecoveryIds().contains(RECOVERY_REFERENCE),
                () -> "Synchro sans confirmation : " + response.getSuccessRecoveryIds());
    }

    private CollectorDailyStakeDto sync(Long creditId, String recoveryReference) {
        DefaultDailyStakeUnitDto unit = new DefaultDailyStakeUnitDto();
        unit.setCreditId(creditId);
        unit.setRecoveryId(recoveryReference);
        unit.setConfirmedAmount(200.0);
        unit.setOperationConsentCode("consent-" + recoveryReference);

        CollectorDailyStakeDto dto = new CollectorDailyStakeDto();
        dto.setCollector(COLLECTOR);
        dto.setSyncConsentCode("sync-" + recoveryReference);
        dto.setStakeUnits(List.of(unit));
        return dto;
    }

    private DistributeArticleDto distribution(Long clientId, Long articleId, int quantity, String reference) {
        StockEntry entry = new StockEntry();
        entry.setArticleId(articleId);
        entry.setQuantity(quantity);
        StockEntryDto articles = new StockEntryDto();
        articles.setArticleEntries(Set.of(entry));

        DistributeArticleDto dto = new DistributeArticleDto();
        dto.setClientId(clientId);
        dto.setArticles(articles);
        dto.setReference(reference);
        return dto;
    }

    private Articles persistArticle(String name, int warehouseQuantity, double purchasePrice, double creditSalePrice) {
        Articles article = new Articles();
        article.setName(name);
        article.setType("PACK");
        article.setMarque("Elykia");
        article.setModel("CREDIT-CHAIN");
        article.setStockQuantity(warehouseQuantity);
        article.setPurchasePrice(purchasePrice);
        article.setSellingPrice(1_200.0);
        article.setCreditSalePrice(creditSalePrice);
        return articlesRepository.saveAndFlush(article);
    }

    private Agency persistAgency() {
        Agency agency = new Agency();
        agency.setCode("CREDIT-CHAIN");
        agency.setName("Agence chaîne crédit");
        agency.setActive(true);
        return agencyRepository.saveAndFlush(agency);
    }

    private void persistCommercial(Long agencyId) {
        UserProfil profil = userProfilRepository.findByName("PROMOTER").orElseGet(() -> {
            UserProfil created = new UserProfil();
            created.setName("PROMOTER");
            created.setState(State.ENABLED);
            return userProfilRepository.saveAndFlush(created);
        });
        UserAccount account = new UserAccount();
        account.setUsername(COLLECTOR);
        account.setPassword("unused-test-password");
        account.setActive(true);
        account.setState(State.ENABLED);
        account.setUserProfil(profil);
        account.setCurrentAgencyId(agencyId);
        userAccountRepository.saveAndFlush(account);
    }

    private Client persistClient(String code, Long agencyId) {
        Client client = new Client();
        client.setFirstname("Client");
        client.setLastname("Credit Chain");
        client.setCode(code);
        client.setPhone("0700000123");
        client.setCollector(COLLECTOR);
        client.setClientType(ClientType.CLIENT);
        client.setCreditInProgress(false);
        client.setAgencyId(agencyId);
        return clientRepository.saveAndFlush(client);
    }

    private void openActivePersonalAdhesion(Client client) {
        Account account = new Account();
        account.setClient(client);
        account.setAccountNumber("ACC-CHAIN-INT-001");
        account.setAccountBalance(500);
        account.setStatus(AccountStatus.ACTIF);
        accountRepository.saveAndFlush(account);
        adhesionService.ensurePersonalFromAccountOpening(client.getId(), 500);
    }

    private void stockInCommercial(Articles article, int quantity, double saleUnitPrice, double purchaseUnitPrice) {
        commercialStockFacade.stockIn(new StockInCommand(
                COLLECTOR,
                article.getId(),
                StockActivityType.CREDIT,
                quantity,
                purchaseUnitPrice,
                saleUnitPrice,
                CommercialStockReferenceType.STOCK_REQUEST,
                null,
                "SEED-CREDIT-CHAIN",
                null,
                LocalDate.now(),
                "test"));
    }
}
