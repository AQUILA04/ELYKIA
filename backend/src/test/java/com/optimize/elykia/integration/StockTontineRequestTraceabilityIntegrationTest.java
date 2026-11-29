package com.optimize.elykia.integration;

import com.optimize.elykia.tontine.application.StockTontineRequestService;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.inventory.domain.ArticleHistory;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.domain.StockMovement;
import com.optimize.elykia.tontine.domain.StockTontineRequest;
import com.optimize.elykia.tontine.domain.StockTontineRequestItem;
import com.optimize.elykia.tontine.domain.TontineStockMovement;
import com.optimize.elykia.tontine.domain.TontineStock;
import com.optimize.elykia.inventory.domain.MovementType;
import com.optimize.elykia.inventory.domain.StockHistoryReferenceType;
import com.optimize.elykia.inventory.domain.StockOperationType;
import com.optimize.elykia.sale.domain.StockRequestStatus;
import com.optimize.elykia.tontine.domain.TontineStockMovementType;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticleHistoryRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockMovementRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.StockTontineRequestRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineStockMovementRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineStockRepository;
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
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class StockTontineRequestTraceabilityIntegrationTest extends IntegrationTestSupport {

    // Stock magasin : seule vérité = positions de l'agence, alimentées par le moteur
    @Autowired
    private com.optimize.elykia.inventory.application.WarehouseStockService warehouseStockService;
    @Autowired
    private com.optimize.elykia.inventory.infrastructure.persistence.WarehouseStockLedgerEntryRepository warehouseLedgerRepository;

    @Autowired
    private StockTontineRequestService stockTontineRequestService;
    @Autowired
    private ArticlesRepository articlesRepository;
    @Autowired
    private StockTontineRequestRepository stockTontineRequestRepository;
    @Autowired
    private StockMovementRepository stockMovementRepository;
    @Autowired
    private ArticleHistoryRepository articleHistoryRepository;
    @Autowired
    private TontineStockRepository tontineStockRepository;
    @Autowired
    private TontineStockMovementRepository tontineStockMovementRepository;
    @Autowired
    private EntityManager entityManager;

    @MockitoBean
    private UserService userService;
    @MockitoBean
    private User currentUser;

    @Test
    void deliverTontineRequest_persistsWarehouseReleaseAndAnnualTontineStockWithLinkedTraces() {
        // Given
        Articles article = persistArticle("CHAINE-TONTINE", 10, 800.0, 1_500.0, 1_800.0);
        StockTontineRequest request = persistValidatedRequest(article, 3, "TRQ-CHAIN-001", "commercial.tontine");
        when(userService.getCurrentUser()).thenReturn(currentUser);
        when(currentUser.getUsername()).thenReturn("magasinier.tontine");

        // When
        stockTontineRequestService.deliver(request.getId());
        entityManager.flush();
        entityManager.clear();

        // Then: sortie magasin, statut et prix figés de la demande tontine
        Articles persistedArticle = articlesRepository.findById(article.getId()).orElseThrow();
        assertEquals(7, persistedArticle.getStockQuantity());
        StockTontineRequest delivered = stockTontineRequestRepository.findByIdWithItems(request.getId()).orElseThrow();
        assertEquals(StockRequestStatus.DELIVERED, delivered.getStatus());
        assertEquals(LocalDate.now(), delivered.getDeliveryDate());
        assertEquals(LocalDate.now(), delivered.getAccountingDate());
        StockTontineRequestItem deliveredItem = delivered.getItems().iterator().next();
        assertEquals(3, deliveredItem.getQuantity());
        assertEquals(1_500.0, deliveredItem.getUnitPrice());
        assertEquals(800.0, deliveredItem.getPurchasePrice());
        assertEquals(4_500.0, delivered.getTotalSalePrice());
        assertEquals(2_400.0, delivered.getTotalPurchasePrice());

        // Then: le grand livre magasin porte la sortie de la demande tontine
        var ledger = ledgerFor(article.getId(), "STOCK_TONTINE_REQUEST");
        assertEquals(1, ledger.size());
        assertEquals(-3, ledger.get(0).getQuantityDelta());
        assertEquals(10, ledger.get(0).getOnHandBefore());
        assertEquals(7, ledger.get(0).getOnHandAfter());
        assertEquals(800.0, ledger.get(0).getUnitCost());
        assertEquals("magasinier.tontine", ledger.get(0).getPerformedBy());
        assertEquals(request.getId(), ledger.get(0).getDocumentId());

        // Then: stock tontine annualisé au bon commercial, avec quantité et valorisation cohérentes
        TontineStock tontineStock = tontineStockRepository
                .findByArticleIdAndCommercialAndYear(article.getId(), "commercial.tontine", LocalDate.now().getYear())
                .orElseThrow();
        assertEquals(article.getId(), tontineStock.getArticleId());
        assertEquals("commercial.tontine", tontineStock.getCommercial());
        assertEquals(LocalDate.now().getYear(), tontineStock.getYear());
        assertEquals(3, tontineStock.getTotalQuantity());
        assertEquals(3, tontineStock.getAvailableQuantity());
        assertEquals(0, tontineStock.getDistributedQuantity());
        assertEquals(0, tontineStock.getQuantityReturned());
        assertEquals(1_500.0, tontineStock.getUnitPrice());
        assertEquals(1_500.0, tontineStock.getWeightedAverageUnitPrice());

        // Then: mouvement tontine relié à la demande source et aux mêmes quantités
        List<TontineStockMovement> tontineMovements = tontineStockMovementRepository
                .findByCollectorAndMovementTypeOrderByOperationDateDesc("commercial.tontine", TontineStockMovementType.STOCK_IN);
        assertEquals(1, tontineMovements.size());
        TontineStockMovement tontineMovement = tontineMovements.get(0);
        assertEquals(tontineStock.getId(), tontineMovement.getTontineStockId());
        assertEquals(article.getId(), tontineMovement.getArticleId());
        assertEquals(0, tontineMovement.getQuantityBefore());
        assertEquals(3, tontineMovement.getQuantityMoved());
        assertEquals(3, tontineMovement.getQuantityAfter());
        assertEquals(request.getId(), tontineMovement.getStockTontineRequestId());
        assertEquals("TRQ-CHAIN-001", tontineMovement.getStockTontineRequestReference());
        assertNotNull(tontineMovement.getOperationDate());
    }

    private Articles persistArticle(String name, int quantity, double purchasePrice, double sellingPrice,
            double creditSalePrice) {
        Articles article = new Articles();
        article.setName(name);
        article.setType("PACK");
        article.setMarque("Elykia");
        article.setModel("M-CHAIN");
        article.setStockQuantity(quantity);
        article.setPurchasePrice(purchasePrice);
        article.setSellingPrice(sellingPrice);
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

    private StockTontineRequest persistValidatedRequest(Articles article, int quantity, String reference, String collector) {
        StockTontineRequest request = new StockTontineRequest();
        request.setReference(reference);
        request.setCollector(collector);
        request.setRequestDate(LocalDate.now());
        request.setValidationDate(LocalDate.now());
        request.setStatus(StockRequestStatus.VALIDATED);
        StockTontineRequestItem item = new StockTontineRequestItem();
        item.setArticle(article);
        item.setItemName(article.getCommercialName() + " " + article.getName());
        item.setQuantity(quantity);
        item.setUnitPrice(article.getSellingPrice());
        item.setPurchasePrice(article.getPurchasePrice());
        request.addItem(item);
        return stockTontineRequestRepository.saveAndFlush(request);
    }
}
