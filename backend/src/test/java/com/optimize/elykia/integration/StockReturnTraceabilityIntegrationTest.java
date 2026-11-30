package com.optimize.elykia.integration;

import com.optimize.elykia.sale.application.StockReturnService;
import com.optimize.elykia.commercialstock.api.CommercialStockFacade;
import com.optimize.elykia.commercialstock.api.CommercialStockMovementType;
import com.optimize.elykia.commercialstock.api.CommercialStockMovementView;
import com.optimize.elykia.commercialstock.api.CommercialStockReferenceType;
import com.optimize.elykia.commercialstock.api.StockActivityType;
import com.optimize.elykia.commercialstock.api.StockInCommand;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.inventory.domain.ArticleHistory;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.domain.StockMovement;
import com.optimize.elykia.sale.domain.StockReturn;
import com.optimize.elykia.sale.domain.StockReturnItem;
import com.optimize.elykia.inventory.domain.MovementType;
import com.optimize.elykia.inventory.domain.StockHistoryReferenceType;
import com.optimize.elykia.inventory.domain.StockOperationType;
import com.optimize.elykia.sale.domain.StockReturnStatus;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticleHistoryRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockMovementRepository;
import com.optimize.elykia.sale.infrastructure.persistence.StockReturnRepository;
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
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class StockReturnTraceabilityIntegrationTest extends IntegrationTestSupport {

    // Stock magasin : seule vérité = positions de l'agence, alimentées par le moteur
    @Autowired
    private com.optimize.elykia.inventory.application.WarehouseStockService warehouseStockService;
    @Autowired
    private com.optimize.elykia.inventory.infrastructure.persistence.WarehouseStockLedgerEntryRepository warehouseLedgerRepository;

    @Autowired
    private StockReturnService stockReturnService;
    @Autowired
    private ArticlesRepository articlesRepository;
    @Autowired
    private StockReturnRepository stockReturnRepository;
    @Autowired
    private StockMovementRepository stockMovementRepository;
    @Autowired
    private ArticleHistoryRepository articleHistoryRepository;
    @Autowired
    private CommercialStockFacade commercialStockFacade;
    @Autowired
    private EntityManager entityManager;

    @MockitoBean
    private UserService userService;
    @MockitoBean
    private User currentUser;

    @Test
    void validateReturn_reintegratesWarehouseAndDecrementsTheContinuousCommercialStockWithTraceability() {
        // Given
        Articles article = persistArticle("CHAINE-RETOUR", 7, 800.0, 1_500.0);
        stockInCommercial("commercial.return", article, 3);
        StockReturn stockReturn = persistCreatedReturn("RET-CHAIN-001", "commercial.return", article, 2);
        when(userService.getCurrentUser()).thenReturn(currentUser);
        when(currentUser.getUsername()).thenReturn("magasinier.return");

        // When
        stockReturnService.validateReturn(stockReturn.getId());
        entityManager.flush();
        entityManager.clear();

        // Then: le magasin est réintégré avec la même quantité que le retour validé
        Articles persistedArticle = articlesRepository.findById(article.getId()).orElseThrow();
        assertEquals(9, persistedArticle.getStockQuantity());
        StockReturn receivedReturn = stockReturnRepository.findByIdWithItems(stockReturn.getId()).orElseThrow();
        assertEquals(StockReturnStatus.RECEIVED, receivedReturn.getStatus());
        assertEquals(LocalDate.now(), receivedReturn.getReceivedDate());

        // Then: le grand livre magasin décrit exactement la réintégration
        var ledger = ledgerFor(article.getId(), "STOCK_RETURN");
        assertEquals(1, ledger.size());
        assertEquals(2, ledger.get(0).getQuantityDelta());
        assertEquals(7, ledger.get(0).getOnHandBefore());
        assertEquals(9, ledger.get(0).getOnHandAfter());
        assertEquals(800.0, ledger.get(0).getUnitCost());
        assertEquals("magasinier.return", ledger.get(0).getPerformedBy());
        assertEquals(stockReturn.getId(), ledger.get(0).getDocumentId());

        // Then: le stock continu du commercial est décrémenté par un mouvement de retour relié au document
        assertEquals(1, commercialStockFacade.availableQuantity("commercial.return", article.getId(), StockActivityType.CREDIT));
        List<CommercialStockMovementView> commercialMovements = commercialStockFacade.getMovements(
                "commercial.return", article.getId(), StockActivityType.CREDIT, CommercialStockMovementType.RETURN,
                LocalDate.now(), LocalDate.now(), 10);
        assertEquals(1, commercialMovements.size());
        CommercialStockMovementView commercialMovement = commercialMovements.get(0);
        assertEquals(-2, commercialMovement.deltaQuantity());
        assertEquals(3, commercialMovement.quantityBefore());
        assertEquals(1, commercialMovement.quantityAfter());
        assertEquals(CommercialStockReferenceType.STOCK_RETURN, commercialMovement.referenceType());
        assertEquals(stockReturn.getId(), commercialMovement.referenceId());
        assertEquals(800.0, commercialMovement.unitPurchaseCost());
        assertNotNull(commercialMovement.accountingDate());
        assertTrue(commercialMovement.accountingDate().equals(LocalDate.now()));
    }

    private Articles persistArticle(String name, int quantity, double purchasePrice, double creditSalePrice) {
        Articles article = new Articles();
        article.setName(name);
        article.setType("PACK");
        article.setMarque("Elykia");
        article.setModel("M-CHAIN");
        article.setStockQuantity(quantity);
        article.setPurchasePrice(purchasePrice);
        article.setSellingPrice(1_200.0);
        article.setCreditSalePrice(creditSalePrice);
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

    private void stockInCommercial(String collector, Articles article, int quantity) {
        commercialStockFacade.stockIn(new StockInCommand(
                collector,
                article.getId(),
                StockActivityType.CREDIT,
                quantity,
                800.0,
                1_500.0,
                CommercialStockReferenceType.STOCK_REQUEST,
                null,
                "SEED-RETURN-CHAIN",
                null,
                LocalDate.now(),
                "test"));
    }

    private StockReturn persistCreatedReturn(String reference, String collector, Articles article, int quantity) {
        StockReturn stockReturn = new StockReturn();
        stockReturn.setReference(reference);
        stockReturn.setCollector(collector);
        stockReturn.setReturnDate(LocalDate.now());
        stockReturn.setStatus(StockReturnStatus.CREATED);
        StockReturnItem item = new StockReturnItem();
        item.setArticle(article);
        item.setQuantity(quantity);
        stockReturn.addItem(item);
        return stockReturnRepository.saveAndFlush(stockReturn);
    }
}
