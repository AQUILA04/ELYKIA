package com.optimize.elykia.integration;

import com.optimize.elykia.sale.application.StockRequestService;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.inventory.domain.ArticleHistory;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.sale.domain.CommercialMonthlyStock;
import com.optimize.elykia.sale.domain.CommercialMonthlyStockItem;
import com.optimize.elykia.sale.domain.CommercialStockMovement;
import com.optimize.elykia.inventory.domain.StockMovement;
import com.optimize.elykia.sale.domain.StockRequest;
import com.optimize.elykia.sale.domain.StockRequestItem;
import com.optimize.elykia.sale.web.dto.PartialDeliveryResponseDTO;
import com.optimize.elykia.sale.domain.CommercialStockMovementType;
import com.optimize.elykia.inventory.domain.MovementType;
import com.optimize.elykia.inventory.domain.StockHistoryReferenceType;
import com.optimize.elykia.inventory.domain.StockOperationType;
import com.optimize.elykia.sale.domain.StockRequestStatus;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticleHistoryRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.sale.infrastructure.persistence.CommercialMonthlyStockRepository;
import com.optimize.elykia.sale.infrastructure.persistence.CommercialStockMovementRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockMovementRepository;
import com.optimize.elykia.sale.infrastructure.persistence.StockRequestRepository;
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
class StockRequestDeliveryTraceabilityIntegrationTest extends IntegrationTestSupport {

    // Stock magasin : seule vérité = positions de l'agence, alimentées par le moteur
    @Autowired
    private com.optimize.elykia.inventory.application.WarehouseStockService warehouseStockService;
    @Autowired
    private com.optimize.elykia.inventory.infrastructure.persistence.WarehouseStockLedgerEntryRepository warehouseLedgerRepository;

    @Autowired
    private StockRequestService stockRequestService;
    @Autowired
    private ArticlesRepository articlesRepository;
    @Autowired
    private StockRequestRepository stockRequestRepository;
    @Autowired
    private StockMovementRepository stockMovementRepository;
    @Autowired
    private ArticleHistoryRepository articleHistoryRepository;
    @Autowired
    private CommercialMonthlyStockRepository monthlyStockRepository;
    @Autowired
    private CommercialStockMovementRepository commercialStockMovementRepository;
    @Autowired
    private EntityManager entityManager;

    @MockitoBean
    private UserService userService;
    @MockitoBean
    private User currentUser;

    @Test
    void deliverRequest_persistsWarehouseLedgerHistoryAndCommercialMonthlyStockAsOneBusinessOperation() {
        // Given
        Articles article = persistArticle("CHAINE-LIVRAISON", 10, 800.0, 1_500.0);
        StockRequest request = persistValidatedRequest(article, 3, "REQ-CHAIN-001", "commercial.chain");
        when(userService.getCurrentUser()).thenReturn(currentUser);
        when(currentUser.getUsername()).thenReturn("magasinier.chain");

        // When
        stockRequestService.deliverRequest(request.getId());
        entityManager.flush();
        entityManager.clear();

        // Then: stock magasin, statut de la demande et prix définitivement appliqués
        Articles persistedArticle = articlesRepository.findById(article.getId()).orElseThrow();
        assertEquals(7, persistedArticle.getStockQuantity());
        StockRequest delivered = stockRequestRepository.findByIdWithItems(request.getId()).orElseThrow();
        assertEquals(StockRequestStatus.DELIVERED, delivered.getStatus());
        assertEquals(LocalDate.now(), delivered.getDeliveryDate());
        assertEquals(LocalDate.now(), delivered.getAccountingDate());
        assertEquals(LocalDate.now().getMonthValue(), delivered.getMonth());
        assertEquals(LocalDate.now().getYear(), delivered.getYear());
        StockRequestItem deliveredItem = delivered.getItems().iterator().next();
        assertEquals(3, deliveredItem.getQuantity());
        assertEquals(1_500.0, deliveredItem.getUnitPrice());
        assertEquals(800.0, deliveredItem.getPurchasePrice());
        assertEquals(4_500.0, delivered.getTotalCreditSalePrice());
        assertEquals(2_400.0, delivered.getTotalPurchasePrice());

        // Then: le grand livre magasin porte la sortie de la demande
        var ledger = ledgerFor(article.getId(), "STOCK_REQUEST");
        assertEquals(1, ledger.size());
        assertEquals(-3, ledger.get(0).getQuantityDelta());
        assertEquals(10, ledger.get(0).getOnHandBefore());
        assertEquals(7, ledger.get(0).getOnHandAfter());
        assertEquals(800.0, ledger.get(0).getUnitCost());
        assertEquals("magasinier.chain", ledger.get(0).getPerformedBy());
        assertEquals(request.getId(), ledger.get(0).getDocumentId());

        // Then: agrégat du commercial enregistré pour la période de livraison, sans toucher une autre période
        CommercialMonthlyStock monthlyStock = monthlyStockRepository
                .findByCollectorAndMonthAndYear("commercial.chain", LocalDate.now().getMonthValue(), LocalDate.now().getYear())
                .orElseThrow();
        assertEquals("commercial.chain", monthlyStock.getCollector());
        assertEquals(LocalDate.now().getMonthValue(), monthlyStock.getMonth());
        assertEquals(LocalDate.now().getYear(), monthlyStock.getYear());
        assertEquals(1, monthlyStock.getItems().size());
        CommercialMonthlyStockItem monthlyItem = monthlyStock.getItems().iterator().next();
        assertEquals(article.getId(), monthlyItem.getArticle().getId());
        assertEquals(3, monthlyItem.getQuantityTaken());
        assertEquals(0, monthlyItem.getQuantitySold());
        assertEquals(0, monthlyItem.getQuantityReturned());
        assertEquals(3, monthlyItem.getQuantityRemaining());
        assertEquals(1_500.0, monthlyItem.getWeightedAverageUnitPrice());
        assertEquals(800.0, monthlyItem.getWeightedAveragePurchasePrice());
        assertEquals(1_500.0, monthlyItem.getLastUnitPrice());
        assertEquals(800.0, monthlyItem.getLastPurchasePrice());

        // Then: mouvement commercial relié à la demande et aux mêmes quantités
        List<CommercialStockMovement> commercialMovements = commercialStockMovementRepository
                .findByCollectorAndMovementTypeOrderByOperationDateDesc("commercial.chain", CommercialStockMovementType.STOCK_IN);
        assertEquals(1, commercialMovements.size());
        CommercialStockMovement commercialMovement = commercialMovements.get(0);
        assertEquals(monthlyItem.getId(), commercialMovement.getStockItem().getId());
        assertEquals(article.getId(), commercialMovement.getArticle().getId());
        assertEquals(0, commercialMovement.getQuantityBefore());
        assertEquals(3, commercialMovement.getQuantityMoved());
        assertEquals(3, commercialMovement.getQuantityAfter());
        assertEquals(800.0, commercialMovement.getUnitPurchasePrice());
        assertEquals(1_500.0, commercialMovement.getUnitSalePrice());
        assertEquals(2_100.0, commercialMovement.getMarginAmount());
        assertEquals("STOCK_REQUEST", commercialMovement.getSourceType());
        assertEquals(request.getId(), commercialMovement.getSourceId());
        assertNotNull(commercialMovement.getOperationDate());
        assertTrue(commercialMovement.getOperationDate().toLocalDate().equals(LocalDate.now()));
    }

    @Test
    void deliverRequest_partialDeliveryPersistsOnlyDeliveredImpactsAndIsolatesTheRemainingQuantities() {
        // Given
        Articles partiallyAvailableArticle = persistArticle("CHAINE-PARTIEL-A", 2, 700.0, 1_400.0);
        Articles unavailableArticle = persistArticle("CHAINE-PARTIEL-B", 0, 900.0, 1_800.0);
        StockRequest request = new StockRequest();
        request.setReference("REQ-CHAIN-PARTIAL-001");
        request.setCollector("commercial.partial");
        request.setRequestDate(LocalDate.now());
        request.setStatus(StockRequestStatus.VALIDATED);
        request.addItem(requestItem(partiallyAvailableArticle, 3));
        request.addItem(requestItem(unavailableArticle, 4));
        request = stockRequestRepository.saveAndFlush(request);
        Long originalRequestId = request.getId();
        when(userService.getCurrentUser()).thenReturn(currentUser);
        when(currentUser.getUsername()).thenReturn("magasinier.partial");

        // When
        PartialDeliveryResponseDTO response = stockRequestService.deliverRequest(request.getId());
        entityManager.flush();
        entityManager.clear();

        // Then: seule la quantité disponible est sortie du magasin
        assertEquals(PartialDeliveryResponseDTO.DeliveryType.PARTIAL, response.getDeliveryType());
        assertEquals(0, articlesRepository.findById(partiallyAvailableArticle.getId()).orElseThrow().getStockQuantity());
        assertEquals(0, articlesRepository.findById(unavailableArticle.getId()).orElseThrow().getStockQuantity());

        // Then: la demande initiale ne contient que la partie livrée et son agrégat commercial est limité à celle-ci
        StockRequest delivered = stockRequestRepository.findByIdWithItems(request.getId()).orElseThrow();
        assertEquals(StockRequestStatus.DELIVERED, delivered.getStatus());
        assertEquals(1, delivered.getItems().size());
        StockRequestItem deliveredItem = delivered.getItems().iterator().next();
        assertEquals(partiallyAvailableArticle.getId(), deliveredItem.getArticle().getId());
        assertEquals(2, deliveredItem.getQuantity());
        assertEquals(2_800.0, delivered.getTotalCreditSalePrice());
        assertEquals(1_400.0, delivered.getTotalPurchasePrice());
        CommercialMonthlyStock monthlyStock = monthlyStockRepository
                .findByCollectorAndMonthAndYear("commercial.partial", LocalDate.now().getMonthValue(), LocalDate.now().getYear())
                .orElseThrow();
        assertEquals(1, monthlyStock.getItems().size());
        CommercialMonthlyStockItem monthlyItem = monthlyStock.getItems().iterator().next();
        assertEquals(partiallyAvailableArticle.getId(), monthlyItem.getArticle().getId());
        assertEquals(2, monthlyItem.getQuantityTaken());
        assertEquals(2, monthlyItem.getQuantityRemaining());

        // Then: la demande validée de reliquat conserve séparément les quantités non livrées
        StockRequest pendingRequest = stockRequestRepository.findAll().stream()
                .filter(candidate -> !candidate.getId().equals(originalRequestId))
                .findFirst()
                .orElseThrow();
        StockRequest reloadedPendingRequest = stockRequestRepository.findByIdWithItems(pendingRequest.getId()).orElseThrow();
        assertEquals(StockRequestStatus.VALIDATED, reloadedPendingRequest.getStatus());
        assertEquals(2, reloadedPendingRequest.getItems().size());
        assertEquals(5, reloadedPendingRequest.getItems().stream().mapToInt(StockRequestItem::getQuantity).sum());
        assertEquals(1, reloadedPendingRequest.getItems().stream()
                .filter(item -> item.getArticle().getId().equals(partiallyAvailableArticle.getId()))
                .findFirst().orElseThrow().getQuantity());
        assertEquals(4, reloadedPendingRequest.getItems().stream()
                .filter(item -> item.getArticle().getId().equals(unavailableArticle.getId()))
                .findFirst().orElseThrow().getQuantity());

        // Then: aucune trace magasin ou commerciale n’est créée pour l’article non livré
        assertEquals(1, ledgerFor(partiallyAvailableArticle.getId(), "STOCK_REQUEST").size());
        assertEquals(0, ledgerFor(unavailableArticle.getId(), "STOCK_REQUEST").size());
        assertEquals(1, commercialStockMovementRepository
                .findByCollectorAndMovementTypeOrderByOperationDateDesc("commercial.partial", CommercialStockMovementType.STOCK_IN)
                .size());
    }

    private StockRequestItem requestItem(Articles article, int quantity) {
        StockRequestItem item = new StockRequestItem();
        item.setArticle(article);
        item.setItemName(article.getCommercialName() + " " + article.getName());
        item.setQuantity(quantity);
        item.setUnitPrice(article.getCreditSalePrice());
        item.setPurchasePrice(article.getPurchasePrice());
        return item;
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

    private StockRequest persistValidatedRequest(Articles article, int quantity, String reference, String collector) {
        StockRequest request = new StockRequest();
        request.setReference(reference);
        request.setCollector(collector);
        request.setRequestDate(LocalDate.now());
        request.setStatus(StockRequestStatus.VALIDATED);
        StockRequestItem item = new StockRequestItem();
        item.setArticle(article);
        item.setItemName(article.getCommercialName() + " " + article.getName());
        item.setQuantity(quantity);
        item.setUnitPrice(article.getCreditSalePrice());
        item.setPurchasePrice(article.getPurchasePrice());
        request.addItem(item);
        return stockRequestRepository.saveAndFlush(request);
    }
}
