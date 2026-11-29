package com.optimize.elykia.inventory.application;

import com.optimize.common.entities.exception.ApplicationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.inventory.web.dto.ReconciliationDto;
import com.optimize.elykia.inventory.domain.ArticleHistory;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.domain.InventoryItem;
import com.optimize.elykia.inventory.domain.InventoryReconciliation;
import com.optimize.elykia.inventory.domain.InventoryItemStatus;
import com.optimize.elykia.inventory.domain.MovementType;
import com.optimize.elykia.inventory.domain.ReconciliationAction;
import com.optimize.elykia.inventory.infrastructure.persistence.InventoryItemRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.InventoryReconciliationRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockMovementRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InventoryReconciliationServiceTest {

    private static final Long INVENTORY_ITEM_ID = 14L;
    private static final String USERNAME = "inventory.manager";

    @Mock
    private InventoryReconciliationRepository reconciliationRepository;
    @Mock
    private InventoryItemRepository inventoryItemRepository;
    @Mock
    private StockMovementRepository stockMovementRepository;
    @Mock
    private ArticlesService articlesService;
    @Mock
    private ArticleHistoryService articleHistoryService;
    @Mock
    private StockMovementService stockMovementService;
    @Mock
    private UserService userService;
    @Mock
    private com.optimize.elykia.inventory.api.InventoryDebtPort inventoryDebtPort;
    @Mock
    private StockValuationFacade stockValuationFacade;
    @Mock
    private WarehouseStockService warehouseStockService;
    @InjectMocks
    private InventoryReconciliationService inventoryReconciliationService;

    private User currentUser;

    @BeforeEach
    void setUp() {
        currentUser = org.mockito.Mockito.mock(User.class);
        inventoryReconciliationService.setWarehouseStockService(warehouseStockService);
    }

    private void givenCurrentUser() {
        when(userService.getCurrentUser()).thenReturn(currentUser);
        when(currentUser.getUsername()).thenReturn(USERNAME);
    }

    private void stubPositionAndAdjustment(Articles article, int before, int delta, int after) {
        var pos = com.optimize.elykia.inventory.domain.WarehouseStockPosition.open(1L, article.getId());
        pos.setOnHandQuantity(before);
        when(warehouseStockService.getOrBuildPositionView(any(), eq(article))).thenReturn(pos);
        var entry = new com.optimize.elykia.inventory.domain.WarehouseStockLedgerEntry();
        entry.setOnHandBefore(before);
        entry.setOnHandAfter(after);
        when(warehouseStockService.adjustPositionStock(any(), eq(article), eq(delta), any(),
                eq("INVENTORY_ADJUSTMENT"), eq("INVENTORY"), any(), any(), any(), eq(USERNAME)))
                .thenReturn(entry);
    }

    @Test
    void reconcileDebt_adjustToPhysical_clampsStockAtZeroAndRecordsOneLedgerEntry() {
        // Given
        givenCurrentUser();
        Articles article = articleWithStock(5);
        InventoryItem item = inventoryItem(article, InventoryItemStatus.DEBT, -8);
        when(inventoryItemRepository.findById(INVENTORY_ITEM_ID)).thenReturn(Optional.of(item));
        stubPositionAndAdjustment(article, 5, -8, 0);
        ReconciliationDto dto = reconciliationDto(ReconciliationAction.ADJUST_TO_PHYSICAL);

        // When
        InventoryItem result = inventoryReconciliationService.reconcileDebt(dto);

        // Then
        assertSame(item, result);
        assertEquals(5, article.getStockQuantity()); // Articles.stockQuantity n'est plus modifié (Lot 1)
        assertEquals(InventoryItemStatus.RECONCILED, item.getStatus());
        assertTrue(item.getDebtCancelled());
        assertFalse(item.getMarkAsDebt());
        assertEquals("Contrôle inventaire", item.getReconciliationComment());
        assertEquals(USERNAME, item.getReconciledBy());

        verify(warehouseStockService).adjustPositionStock(any(), eq(article), eq(-8), any(),
                eq("INVENTORY_ADJUSTMENT"), eq("INVENTORY"), any(), any(), contains("Correction erreur"), eq(USERNAME));
        verify(inventoryItemRepository).save(item);
        verify(reconciliationRepository).save(any(InventoryReconciliation.class));
    }

    @Test
    void reconcileDebt_markAsDebt_adjustsStockToPhysicalAndFlagsDebt() {
        // Given
        givenCurrentUser();
        Articles article = articleWithStock(12);
        InventoryItem item = inventoryItem(article, InventoryItemStatus.DEBT, -3);
        when(inventoryItemRepository.findById(INVENTORY_ITEM_ID)).thenReturn(Optional.of(item));
        stubPositionAndAdjustment(article, 12, -3, 9);
        ReconciliationDto dto = reconciliationDto(ReconciliationAction.MARK_AS_DEBT);

        // When
        InventoryItem result = inventoryReconciliationService.reconcileDebt(dto);

        // Then — position alignée au physique (12 - 3 = 9), Articles.stockQuantity inchangé, dette flaguée
        assertSame(item, result);
        assertEquals(12, article.getStockQuantity());
        assertEquals(InventoryItemStatus.RECONCILED, item.getStatus());
        assertTrue(item.getMarkAsDebt());
        assertFalse(item.getDebtCancelled());
        verify(warehouseStockService).adjustPositionStock(any(), eq(article), eq(-3), any(),
                eq("INVENTORY_ADJUSTMENT"), eq("INVENTORY"), any(), any(), contains("Dette magasinier"), eq(USERNAME));
    }

    @Test
    void reconcileSurplus_increasesStockAndRecordsInventoryAdjustment() {
        // Given
        givenCurrentUser();
        Articles article = articleWithStock(10);
        InventoryItem item = inventoryItem(article, InventoryItemStatus.SURPLUS, 4);
        when(inventoryItemRepository.findById(INVENTORY_ITEM_ID)).thenReturn(Optional.of(item));
        stubPositionAndAdjustment(article, 10, 4, 14);
        ReconciliationDto dto = reconciliationDto(ReconciliationAction.MARK_AS_SURPLUS);

        // When
        InventoryItem result = inventoryReconciliationService.reconcileSurplus(dto);

        // Then
        assertSame(item, result);
        assertEquals(10, article.getStockQuantity());
        assertEquals(InventoryItemStatus.RECONCILED, item.getStatus());
        assertEquals("Contrôle inventaire", item.getReconciliationComment());
        verify(warehouseStockService).adjustPositionStock(any(), eq(article), eq(4), any(),
                eq("INVENTORY_ADJUSTMENT"), eq("INVENTORY"), any(), any(), contains("Surplus"), eq(USERNAME));
    }

    @Test
    void reconcileDebt_rejectsItemThatIsNotInDebt() {
        // Given
        InventoryItem item = inventoryItem(articleWithStock(8), InventoryItemStatus.SURPLUS, 2);
        when(inventoryItemRepository.findById(INVENTORY_ITEM_ID)).thenReturn(Optional.of(item));

        // When / Then
        assertThrows(ApplicationException.class,
                () -> inventoryReconciliationService.reconcileDebt(reconciliationDto(ReconciliationAction.ADJUST_TO_PHYSICAL)));
        verify(reconciliationRepository, never()).save(any());
        verify(articlesService, never()).update(any());
    }

    @Test
    void adjustStockToPhysical_rejectsItemWithoutDiscrepancy() {
        // Given
        InventoryItem item = inventoryItem(articleWithStock(8), InventoryItemStatus.VALIDATED, 0);
        when(inventoryItemRepository.findById(INVENTORY_ITEM_ID)).thenReturn(Optional.of(item));

        // When / Then
        assertThrows(ApplicationException.class,
                () -> inventoryReconciliationService.adjustStockToPhysical(INVENTORY_ITEM_ID, "Aucun écart"));
        verify(reconciliationRepository, never()).save(any());
    }

    private ReconciliationDto reconciliationDto(ReconciliationAction action) {
        ReconciliationDto dto = new ReconciliationDto();
        dto.setInventoryItemId(INVENTORY_ITEM_ID);
        dto.setAction(action);
        dto.setComment("Contrôle inventaire");
        return dto;
    }

    private Articles articleWithStock(int stockQuantity) {
        Articles article = new Articles();
        article.setId(7L);
        article.setName("Article test");
        article.setStockQuantity(stockQuantity);
        return article;
    }

    private InventoryItem inventoryItem(Articles article, InventoryItemStatus status, int difference) {
        InventoryItem item = new InventoryItem();
        item.setId(INVENTORY_ITEM_ID);
        item.setArticle(article);
        item.setStatus(status);
        item.setSystemQuantity(article.getStockQuantity());
        item.setPhysicalQuantity(article.getStockQuantity() + difference);
        item.setDifference(difference);
        return item;
    }
}
