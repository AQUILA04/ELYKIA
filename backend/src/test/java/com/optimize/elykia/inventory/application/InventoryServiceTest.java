package com.optimize.elykia.inventory.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.ApplicationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.inventory.web.dto.PhysicalQuantitySubmissionDto;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.domain.Inventory;
import com.optimize.elykia.inventory.domain.InventoryItem;
import com.optimize.elykia.inventory.domain.InventoryItemStatus;
import com.optimize.elykia.inventory.domain.InventoryStatus;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.InventoryItemRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.InventoryRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InventoryServiceTest {

    private static final Long INVENTORY_ID = 101L;

    @Mock
    private InventoryRepository inventoryRepository;
    @Mock
    private InventoryItemRepository inventoryItemRepository;
    @Mock
    private ArticlesRepository articlesRepository;
    @Mock
    private UserService userService;
    @Mock
    private WarehouseStockService warehouseStockService;
    @InjectMocks
    private InventoryService inventoryService;

    @org.junit.jupiter.api.BeforeEach
    void wireWarehouseStock() {
        inventoryService.setWarehouseStockService(warehouseStockService);
    }

    private void stubWarehousePosition(Articles article, int onHand) {
        var pos = com.optimize.elykia.inventory.domain.WarehouseStockPosition.open(1L, article.getId());
        pos.setOnHandQuantity(onHand);
        when(warehouseStockService.getOrBuildPositionView(any(), eq(article))).thenReturn(pos);
    }

    @Test
    void createInventory_snapshotsAllEnabledArticlesIntoPendingItems() {
        // Given
        User currentUser = mock(User.class);
        when(userService.getCurrentUser()).thenReturn(currentUser);
        when(currentUser.getUsername()).thenReturn("inventory.manager");
        when(inventoryRepository.findCurrentInventory()).thenReturn(Optional.empty());
        when(warehouseStockService.resolveAgencyId(null)).thenReturn(1L);
        Articles first = article(1L, "Article A", 12);
        Articles second = article(2L, "Article B", 4);
        stubWarehousePosition(first, 12);
        stubWarehousePosition(second, 4);
        when(articlesRepository.findByState(eq(State.ENABLED), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(first, second)));
        when(inventoryRepository.save(any(Inventory.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // When
        Inventory inventory = inventoryService.createInventory();

        // Then
        assertEquals(InventoryStatus.DRAFT, inventory.getStatus());
        assertEquals(1L, inventory.getAgencyId());
        assertEquals("inventory.manager", inventory.getCreatedByUser());
        assertEquals(2, inventory.getItems().size());
        assertTrue(inventory.getItems().stream().allMatch(item -> item.getStatus() == InventoryItemStatus.PENDING));
        assertEquals(List.of(12, 4), inventory.getItems().stream().map(InventoryItem::getSystemQuantity).toList());
        assertTrue(inventory.getItems().stream().allMatch(item -> item.getInventory() == inventory));
        verify(inventoryRepository).save(inventory);
    }

    @Test
    void createInventory_rejectsNewInventoryWhileAnotherIsInProgress() {
        // Given
        Inventory current = new Inventory();
        current.setStatus(InventoryStatus.IN_PROGRESS);
        when(inventoryRepository.findCurrentInventory()).thenReturn(Optional.of(current));

        // When / Then
        assertThrows(ApplicationException.class, () -> inventoryService.createInventory());
        verify(articlesRepository, never()).findByState(eq(State.ENABLED), any(Pageable.class));
        verify(inventoryRepository, never()).save(any());
    }

    @Test
    void submitPhysicalQuantities_calculatesDebtDifferenceAndMovesInventoryToInProgress() {
        // Given
        Inventory inventory = inventory(InventoryStatus.DRAFT);
        Articles article = article(7L, "Article à compter", 10);
        InventoryItem item = inventoryItem(inventory, article, InventoryItemStatus.PENDING);
        when(inventoryRepository.findById(INVENTORY_ID)).thenReturn(Optional.of(inventory));
        when(inventoryItemRepository.findByInventoryId(INVENTORY_ID)).thenReturn(List.of(item));
        when(inventoryRepository.saveAndFlush(inventory)).thenReturn(inventory);
        PhysicalQuantitySubmissionDto dto = new PhysicalQuantitySubmissionDto();
        dto.setInventoryId(INVENTORY_ID);
        dto.setItems(Map.of(7L, 6));

        // When
        Inventory result = inventoryService.submitPhysicalQuantities(dto);

        // Then
        assertEquals(InventoryStatus.IN_PROGRESS, result.getStatus());
        assertEquals(6, item.getPhysicalQuantity());
        assertEquals(-4, item.getDifference());
        assertEquals(InventoryItemStatus.DEBT, item.getStatus());
        verify(inventoryRepository).saveAndFlush(inventory);
    }

    @Test
    void finalizeInventory_rejectsWhenARecordedDiscrepancyIsStillUnreconciled() {
        // Given
        Inventory inventory = inventory(InventoryStatus.IN_PROGRESS);
        InventoryItem debt = inventoryItem(inventory, article(4L, "Article dette", 10), InventoryItemStatus.DEBT);
        debt.setDifference(-2);
        when(inventoryRepository.findById(INVENTORY_ID)).thenReturn(Optional.of(inventory));
        when(inventoryItemRepository.findByInventoryIdAndDifferenceNotZero(INVENTORY_ID)).thenReturn(List.of(debt));

        // When / Then
        assertThrows(ApplicationException.class, () -> inventoryService.finalizeInventory(INVENTORY_ID));
        verify(inventoryRepository, never()).saveAndFlush(any());
    }

    @Test
    void finalizeInventory_completesWhenEveryDiscrepancyIsReconciled() {
        // Given
        Inventory inventory = inventory(InventoryStatus.IN_PROGRESS);
        InventoryItem reconciled = inventoryItem(inventory, article(9L, "Article régularisé", 10), InventoryItemStatus.RECONCILED);
        reconciled.setDifference(-1);
        when(inventoryRepository.findById(INVENTORY_ID)).thenReturn(Optional.of(inventory));
        when(inventoryItemRepository.findByInventoryIdAndDifferenceNotZero(INVENTORY_ID)).thenReturn(List.of(reconciled));
        when(inventoryRepository.saveAndFlush(inventory)).thenReturn(inventory);

        // When
        Inventory result = inventoryService.finalizeInventory(INVENTORY_ID);

        // Then
        assertEquals(InventoryStatus.COMPLETED, result.getStatus());
        assertNotNull(result.getCompletedAt());
        verify(inventoryRepository).saveAndFlush(inventory);
    }

    @Test
    void cancelDraftInventory_marksDraftAsCancelledWithoutTouchingStock() {
        Inventory inventory = inventory(InventoryStatus.DRAFT);
        InventoryItem pending = inventoryItem(inventory, article(3L, "Article brouillon", 15), InventoryItemStatus.PENDING);
        when(inventoryRepository.findById(INVENTORY_ID)).thenReturn(Optional.of(inventory));
        when(inventoryItemRepository.findByInventoryId(INVENTORY_ID)).thenReturn(List.of(pending));
        when(inventoryRepository.saveAndFlush(inventory)).thenReturn(inventory);

        Inventory result = inventoryService.cancelDraftInventory(INVENTORY_ID);

        assertEquals(InventoryStatus.CANCELLED, result.getStatus());
        assertNotNull(result.getCompletedAt());
        assertEquals(15, pending.getArticle().getStockQuantity());
        verify(inventoryRepository).saveAndFlush(inventory);
    }

    @Test
    void cancelDraftInventory_rejectsInventoryThatIsNoLongerDraft() {
        Inventory inventory = inventory(InventoryStatus.IN_PROGRESS);
        when(inventoryRepository.findById(INVENTORY_ID)).thenReturn(Optional.of(inventory));

        assertThrows(ApplicationException.class, () -> inventoryService.cancelDraftInventory(INVENTORY_ID));
        verify(inventoryRepository, never()).saveAndFlush(any());
    }

    @Test
    void cancelDraftInventory_rejectsDraftThatAlreadyHasAPhysicalQuantity() {
        Inventory inventory = inventory(InventoryStatus.DRAFT);
        InventoryItem counted = inventoryItem(inventory, article(3L, "Article compté", 15), InventoryItemStatus.PENDING);
        counted.setPhysicalQuantity(12);
        when(inventoryRepository.findById(INVENTORY_ID)).thenReturn(Optional.of(inventory));
        when(inventoryItemRepository.findByInventoryId(INVENTORY_ID)).thenReturn(List.of(counted));

        assertThrows(ApplicationException.class, () -> inventoryService.cancelDraftInventory(INVENTORY_ID));
        verify(inventoryRepository, never()).saveAndFlush(any());
    }

    @Test
    void suspendInventory_movesDraftToSuspended() {
        Inventory inventory = inventory(InventoryStatus.DRAFT);
        when(inventoryRepository.findById(INVENTORY_ID)).thenReturn(Optional.of(inventory));
        when(inventoryRepository.saveAndFlush(inventory)).thenReturn(inventory);

        Inventory result = inventoryService.suspendInventory(INVENTORY_ID);

        assertEquals(InventoryStatus.SUSPENDED, result.getStatus());
    }

    @Test
    void suspendInventory_rejectsCompletedInventory() {
        Inventory inventory = inventory(InventoryStatus.COMPLETED);
        when(inventoryRepository.findById(INVENTORY_ID)).thenReturn(Optional.of(inventory));

        assertThrows(ApplicationException.class, () -> inventoryService.suspendInventory(INVENTORY_ID));
        verify(inventoryRepository, never()).saveAndFlush(any());
    }

    @Test
    void resumeInventory_refreshesSnapshotClearsPhysicalQuantitiesAndAddsMissingArticles() {
        Inventory inventory = inventory(InventoryStatus.SUSPENDED);
        Articles existing = article(3L, "Article déjà suivi", 20);
        InventoryItem counted = inventoryItem(inventory, existing, InventoryItemStatus.DEBT);
        counted.setPhysicalQuantity(12);
        counted.setDifference(-3);
        counted.setReconciliationComment("ancien écart");
        Articles createdDuringSuspension = article(8L, "Article nouveau", 5);
        stubWarehousePosition(existing, 20);
        stubWarehousePosition(createdDuringSuspension, 5);
        when(inventoryRepository.findById(INVENTORY_ID)).thenReturn(Optional.of(inventory));
        when(inventoryItemRepository.findByInventoryId(INVENTORY_ID)).thenReturn(List.of(counted));
        when(articlesRepository.findByState(eq(State.ENABLED), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(existing, createdDuringSuspension)));
        when(inventoryRepository.saveAndFlush(inventory)).thenReturn(inventory);

        Inventory result = inventoryService.resumeInventory(INVENTORY_ID);

        assertEquals(InventoryStatus.IN_PROGRESS, result.getStatus());
        assertEquals(20, counted.getSystemQuantity());
        assertNull(counted.getPhysicalQuantity());
        assertNull(counted.getDifference());
        assertEquals(InventoryItemStatus.PENDING, counted.getStatus());
        assertNull(counted.getReconciliationComment());
        assertEquals(1, result.getItems().size());
        InventoryItem added = result.getItems().get(0);
        assertEquals(8L, added.getArticle().getId());
        assertEquals(5, added.getSystemQuantity());
        assertEquals(InventoryItemStatus.PENDING, added.getStatus());
    }

    @Test
    void resumeInventory_rejectsInventoryThatIsNotSuspended() {
        Inventory inventory = inventory(InventoryStatus.IN_PROGRESS);
        when(inventoryRepository.findById(INVENTORY_ID)).thenReturn(Optional.of(inventory));

        assertThrows(ApplicationException.class, () -> inventoryService.resumeInventory(INVENTORY_ID));
        verify(articlesRepository, never()).findByState(eq(State.ENABLED), any(Pageable.class));
    }

    private Inventory inventory(InventoryStatus status) {
        Inventory inventory = new Inventory();
        inventory.setId(INVENTORY_ID);
        inventory.setStatus(status);
        return inventory;
    }

    private Articles article(Long id, String name, int stockQuantity) {
        Articles article = new Articles();
        article.setId(id);
        article.setName(name);
        article.setStockQuantity(stockQuantity);
        return article;
    }

    private InventoryItem inventoryItem(Inventory inventory, Articles article, InventoryItemStatus status) {
        InventoryItem item = new InventoryItem();
        item.setInventory(inventory);
        item.setArticle(article);
        item.setSystemQuantity(article.getStockQuantity());
        item.setStatus(status);
        return item;
    }
}
