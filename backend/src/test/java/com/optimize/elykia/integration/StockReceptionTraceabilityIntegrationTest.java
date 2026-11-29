package com.optimize.elykia.integration;

import com.optimize.elykia.inventory.application.StockReceptionService;
import com.optimize.elykia.inventory.application.StockValuationFacade;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.inventory.web.dto.StockReceptionDto;
import com.optimize.elykia.inventory.domain.ArticleHistory;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.finance.domain.ExpenseType;
import com.optimize.elykia.inventory.domain.StockReception;
import com.optimize.elykia.inventory.domain.StockReceptionItem;
import com.optimize.elykia.inventory.domain.ReceptionStatus;
import com.optimize.elykia.inventory.domain.StockHistoryReferenceType;
import com.optimize.elykia.inventory.domain.StockOperationType;
import com.optimize.elykia.inventory.web.mapper.StockReceptionMapper;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticleHistoryRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.finance.infrastructure.persistence.ExpenseTypeRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockReceptionRepository;
import com.optimize.elykia.finance.application.ExpenseService;
import com.optimize.elykia.shared.security.UserProfilConstant;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class StockReceptionTraceabilityIntegrationTest extends IntegrationTestSupport {

    // Stock magasin : seule vérité = positions de l'agence, alimentées par le moteur
    @Autowired
    private com.optimize.elykia.inventory.application.WarehouseStockService warehouseStockService;
    @Autowired
    private com.optimize.elykia.inventory.infrastructure.persistence.WarehouseStockLedgerEntryRepository warehouseLedgerRepository;

    @Autowired
    private StockReceptionService stockReceptionService;
    @Autowired
    private ArticlesRepository articlesRepository;
    @Autowired
    private StockReceptionRepository stockReceptionRepository;
    @Autowired
    private ArticleHistoryRepository articleHistoryRepository;
    @Autowired
    private StockValuationFacade stockValuationFacade;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private ExpenseTypeRepository expenseTypeRepository;

    @MockitoBean
    private UserService userService;
    @MockitoBean
    private StockReceptionMapper stockReceptionMapper;
    @MockitoBean
    private ExpenseService expenseService;
    @MockitoBean
    private User currentUser;

    @Test
    void validateReception_persistsArticleQuantityValuationStatusAndTraceabilityAsOneBusinessOperation() {
        // Given
        Articles article = persistArticle("CHAINE-RECEPTION", 10, 100.0);
        persistApprovisionnementExpenseType();
        StockReception reception = persistPendingReception(article, 5, 120.0, "REC-CHAIN-001");
        when(userService.getCurrentUser()).thenReturn(currentUser);
        when(currentUser.getUsername()).thenReturn("admin.stock");
        when(currentUser.getPermissions()).thenReturn(java.util.Set.of(
                new com.optimize.common.securities.models.UserPermission(
                        com.optimize.elykia.shared.security.UserPermissionConstant.VALIDATE_RECEPTION)));
        when(stockReceptionMapper.toDto(any(StockReception.class))).thenReturn(new StockReceptionDto());

        // When
        stockReceptionService.validateReception(reception.getId(), null);
        entityManager.flush();
        entityManager.clear();

        // Then: article magasin et valorisation persistée au prix catalogue (100), pas au snapshot (120)
        Articles persistedArticle = articlesRepository.findById(article.getId()).orElseThrow();
        assertEquals(15, persistedArticle.getStockQuantity());
        assertEquals(100.0, persistedArticle.getPurchasePrice());
        assertEquals(LocalDate.now(), persistedArticle.getLastRestockDate());
        assertEquals(1_500.0, stockValuationFacade.getStockValuation(persistedArticle));

        // Then: agrégat opérationnel de réception valorisé au prix catalogue du jour
        StockReception persistedReception = stockReceptionRepository.findByIdWithItems(reception.getId()).orElseThrow();
        assertEquals(ReceptionStatus.VALIDATED, persistedReception.getStatus());
        assertEquals("admin.stock", persistedReception.getValidatedBy());
        assertNotNull(persistedReception.getValidatedAt());
        assertEquals(1, persistedReception.getItems().size());
        assertEquals(500.0, persistedReception.getTotalAmount());
        StockReceptionItem persistedItem = persistedReception.getItems().iterator().next();
        assertEquals(100.0, persistedItem.getUnitPrice());
        assertEquals(500.0, persistedItem.getTotalPrice());

        // Then: le grand livre magasin relie l'entrée à la réception validée
        var ledger = ledgerFor(article.getId(), "STOCK_RECEPTION");
        assertEquals(1, ledger.size());
        assertEquals(5, ledger.get(0).getQuantityDelta());
        assertEquals(10, ledger.get(0).getOnHandBefore());
        assertEquals(15, ledger.get(0).getOnHandAfter());
        assertEquals(100.0, ledger.get(0).getUnitCost());
        assertEquals("admin.stock", ledger.get(0).getPerformedBy());
        assertEquals(reception.getId(), ledger.get(0).getDocumentId());

    }

    private void persistApprovisionnementExpenseType() {
        if (expenseTypeRepository.findByName("Approvisionnement").isPresent()) {
            return;
        }
        ExpenseType expenseType = new ExpenseType();
        expenseType.setName("Approvisionnement");
        expenseType.setCode("APPROVISIONNEMENT");
        expenseType.setDescription("Dépenses liées à l'approvisionnement");
        expenseTypeRepository.saveAndFlush(expenseType);
    }

    private Articles persistArticle(String name, int quantity, double purchasePrice) {
        Articles article = new Articles();
        article.setName(name);
        article.setType("PACK");
        article.setMarque("Elykia");
        article.setModel("M-CHAIN");
        article.setStockQuantity(quantity);
        article.setPurchasePrice(purchasePrice);
        article.setSellingPrice(150.0);
        article.setCreditSalePrice(180.0);
        Articles saved = articlesRepository.saveAndFlush(article);
        seedWarehouseStock(saved, quantity);
        return saved;
    }

    /** Écritures du grand livre magasin produites par un type de document (hors stock initial du test). */
    private java.util.List<com.optimize.elykia.inventory.domain.WarehouseStockLedgerEntry> ledgerFor(Long articleId, String documentType) {
        return warehouseLedgerRepository.findAll().stream()
                .filter(e -> articleId.equals(e.getArticleId()) && documentType.equals(e.getDocumentType()))
                .toList();
    }

    /** Stock initial passé par le moteur (position + lot FIFO + journal), jamais par Articles.stockQuantity. */
    private void seedWarehouseStock(Articles article, int quantity) {
        if (quantity > 0) {
            warehouseStockService.enterStockWithFifo(null, article.getId(), quantity, article.getPurchasePrice(),
                    "ENTREE", "TEST_SEED", article.getId(), "SEED-" + article.getId(), "test", "Stock initial", "test");
        }
    }

    private StockReception persistPendingReception(Articles article, int quantity, double unitPrice, String reference) {
        StockReception reception = new StockReception();
        reception.setReference(reference);
        reception.setReceptionDate(LocalDate.now());
        reception.setReceivedBy("magasinier.a");
        reception.setStatus(ReceptionStatus.PENDING);
        reception.setTotalAmount(0.0);

        StockReceptionItem item = new StockReceptionItem();
        item.setArticle(article);
        item.setQuantity(quantity);
        item.setUnitPrice(unitPrice);
        item.setTotalPrice(unitPrice * quantity);
        reception.addItem(item);
        return stockReceptionRepository.saveAndFlush(reception);
    }
}
