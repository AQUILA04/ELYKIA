package com.optimize.elykia.inventory.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.ApplicationException;
import com.optimize.common.entities.service.GenericService;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.inventory.web.dto.InventoryDto;
import com.optimize.elykia.inventory.web.dto.InventoryItemDto;
import com.optimize.elykia.inventory.web.dto.InventorySummaryDto;
import com.optimize.elykia.inventory.web.dto.PhysicalQuantitySubmissionDto;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.domain.Inventory;
import com.optimize.elykia.inventory.domain.InventoryItem;
import com.optimize.elykia.inventory.domain.InventoryItemStatus;
import com.optimize.elykia.inventory.domain.InventoryStatus;
import com.optimize.elykia.shared.monitoring.BusinessMetricsPublisher;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.InventoryItemRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.InventoryRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class InventoryService extends GenericService<Inventory, Long> {

    private final InventoryRepository inventoryRepository;
    private final InventoryItemRepository inventoryItemRepository;
    private final ArticlesRepository articlesRepository;
    private final UserService userService;
    private BusinessMetricsPublisher metricsPublisher;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setMetricsPublisher(BusinessMetricsPublisher metricsPublisher) {
        this.metricsPublisher = metricsPublisher;
    }

    protected InventoryService(InventoryRepository repository,
                               InventoryItemRepository inventoryItemRepository,
                               ArticlesRepository articlesRepository,
                               UserService userService) {
        super(repository);
        this.inventoryRepository = repository;
        this.inventoryItemRepository = inventoryItemRepository;
        this.articlesRepository = articlesRepository;
        this.userService = userService;
    }

    private WarehouseStockService warehouseStockService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setWarehouseStockService(WarehouseStockService warehouseStockService) {
        this.warehouseStockService = warehouseStockService;
    }

    public InventoryRepository getRepository() {
        return inventoryRepository;
    }

    @Transactional
    public Inventory createInventory() {
        // Vérifier qu'il n'y a pas d'inventaire en cours
        if (!canCreateNewInventory()) {
            throw new ApplicationException("Un inventaire est déjà en cours. Veuillez finaliser l'inventaire en cours avant d'en créer un nouveau.");
        }

        Long agencyId = warehouseStockService != null ? warehouseStockService.resolveAgencyId(null) : null;
        Inventory inventory = new Inventory();
        inventory.setAgencyId(agencyId);
        inventory.setInventoryDate(LocalDate.now());
        inventory.setStatus(InventoryStatus.DRAFT);
        inventory.setCreatedByUser(userService.getCurrentUser().getUsername());
        if (metricsPublisher != null) {
            metricsPublisher.inventoryCreated();
        }

        // Récupérer tous les articles actifs
        Page<Articles> articlesPage = articlesRepository.findByState(State.ENABLED, Pageable.unpaged());
        List<Articles> articles = articlesPage.getContent();

        // Créer un InventoryItem pour chaque article avec la quantité de la position agence
        for (Articles article : articles) {
            InventoryItem item = new InventoryItem();
            item.setInventory(inventory);
            item.setArticle(article);
            int systemQty = resolveSystemQuantity(agencyId, article);
            item.setSystemQuantity(systemQty);
            item.setStatus(InventoryItemStatus.PENDING);
            inventory.addItem(item);
        }

        return create(inventory);
    }

    private int resolveSystemQuantity(Long agencyId, Articles article) {
        if (warehouseStockService != null) {
            return warehouseStockService.getOrBuildPositionView(agencyId, article).getOnHandQuantity();
        }
        return 0;
    }

    public boolean canCreateNewInventory() {
        Optional<Inventory> currentInventory = inventoryRepository.findCurrentInventory();
        return currentInventory.isEmpty();
    }

    public Optional<Inventory> getCurrentInventory() {
        return inventoryRepository.findCurrentInventory();
    }

    public Inventory getInventoryById(Long id) {
        Inventory inventory = getById(id);
        // Force load items + articles for DTO mapping
        inventory.getItems().forEach(item -> {
            if (item.getArticle() != null) {
                item.getArticle().getName();
            }
        });
        return inventory;
    }

    public Page<Inventory> getAllInventories(Pageable pageable) {
        return getAll(pageable);
    }

    public Page<InventorySummaryDto> getInventorySummaries(
            InventoryStatus status, LocalDate fromDate, LocalDate toDate, Pageable pageable) {
        Page<Inventory> page = inventoryRepository.findFiltered(status, fromDate, toDate, pageable);
        return page.map(this::toInventorySummaryDto);
    }

    public InventorySummaryDto toInventorySummaryDto(Inventory inventory) {
        return InventorySummaryDto.builder()
                .id(inventory.getId())
                .inventoryDate(inventory.getInventoryDate())
                .status(inventory.getStatus())
                .createdByUser(inventory.getCreatedByUser())
                .completedAt(inventory.getCompletedAt())
                .itemCount(inventoryItemRepository.countByInventoryId(inventory.getId()))
                .discrepancyCount(inventoryItemRepository.countDiscrepanciesByInventoryId(inventory.getId()))
                .build();
    }

    @Transactional
    public Inventory submitPhysicalQuantities(PhysicalQuantitySubmissionDto dto) {
        Inventory inventory = getById(dto.getInventoryId());

        if (inventory.getStatus() != InventoryStatus.DRAFT && inventory.getStatus() != InventoryStatus.IN_PROGRESS) {
            throw new ApplicationException("Impossible de modifier les quantités physiques. L'inventaire n'est plus en cours.");
        }

        Map<Long, Integer> quantities = dto.getItems();
        List<InventoryItem> items = inventoryItemRepository.findByInventoryId(inventory.getId());

        for (InventoryItem item : items) {
            Long articleId = item.getArticle().getId();
            if (quantities.containsKey(articleId)) {
                item.setPhysicalQuantity(quantities.get(articleId));
                item.calculateDifference();
            }
        }

        // Mettre à jour le statut de l'inventaire
        inventory.setStatus(InventoryStatus.IN_PROGRESS);
        update(inventory);

        return inventory;
    }

    public List<InventoryItemDto> getInventoryItems(Long inventoryId) {
        List<InventoryItem> items = inventoryItemRepository.findByInventoryId(inventoryId);
        return items.stream()
                .map(this::toInventoryItemDto)
                .collect(Collectors.toList());
    }

    public List<InventoryItemDto> getInventoryItemsWithDiscrepancies(Long inventoryId) {
        List<InventoryItem> items = inventoryItemRepository.findByInventoryIdAndDifferenceNotZero(inventoryId);
        return items.stream()
                .map(this::toInventoryItemDto)
                .collect(Collectors.toList());
    }

    @Transactional
    public Inventory finalizeInventory(Long inventoryId) {
        Inventory inventory = getById(inventoryId);

        if (inventory.getStatus() != InventoryStatus.IN_PROGRESS && inventory.getStatus() != InventoryStatus.RECONCILED) {
            throw new ApplicationException("Seuls les inventaires en cours ou réconciliés peuvent être finalisés.");
        }

        // Vérifier que tous les écarts sont réconciliés
        List<InventoryItem> itemsWithDiscrepancies = inventoryItemRepository.findByInventoryIdAndDifferenceNotZero(inventoryId);
        List<InventoryItem> unreconciledItems = itemsWithDiscrepancies.stream()
                .filter(item -> item.getStatus() != InventoryItemStatus.RECONCILED && item.getStatus() != InventoryItemStatus.VALIDATED)
                .collect(Collectors.toList());

        if (!unreconciledItems.isEmpty()) {
            if (metricsPublisher != null) {
                metricsPublisher.inventoryFinalizationBlocked();
            }
            throw new ApplicationException("Impossible de finaliser l'inventaire. Il reste des écarts non réconciliés.");
        }

        inventory.setStatus(InventoryStatus.COMPLETED);
        if (metricsPublisher != null) {
            metricsPublisher.inventoryFinalized();
        }
        inventory.setCompletedAt(LocalDateTime.now());
        return update(inventory);
    }

    @Transactional
    public Inventory cancelDraftInventory(Long inventoryId) {
        Inventory inventory = getById(inventoryId);
        if (inventory.getStatus() != InventoryStatus.DRAFT) {
            throw new ApplicationException("Seul un inventaire en brouillon peut être annulé.");
        }
        boolean hasPhysicalQuantity = inventoryItemRepository.findByInventoryId(inventoryId).stream()
                .anyMatch(item -> item.getPhysicalQuantity() != null);
        if (hasPhysicalQuantity) {
            throw new ApplicationException("Impossible d'annuler cet inventaire : des quantités physiques ont déjà été saisies.");
        }
        inventory.setStatus(InventoryStatus.CANCELLED);
        inventory.setCompletedAt(LocalDateTime.now());
        return update(inventory);
    }

    @Transactional
    public Inventory suspendInventory(Long inventoryId) {
        Inventory inventory = getById(inventoryId);
        if (inventory.getStatus() != InventoryStatus.DRAFT && inventory.getStatus() != InventoryStatus.IN_PROGRESS) {
            throw new ApplicationException("Seuls les inventaires en brouillon ou en cours peuvent être suspendus.");
        }
        inventory.setStatus(InventoryStatus.SUSPENDED);
        return update(inventory);
    }

    @Transactional
    public Inventory resumeInventory(Long inventoryId) {
        Inventory inventory = getById(inventoryId);
        if (inventory.getStatus() != InventoryStatus.SUSPENDED) {
            throw new ApplicationException("Seul un inventaire suspendu peut être repris.");
        }

        Long agencyId = inventory.getAgencyId();
        List<InventoryItem> items = inventoryItemRepository.findByInventoryId(inventoryId);
        Set<Long> existingArticleIds = new HashSet<>();
        for (InventoryItem item : items) {
            Articles article = item.getArticle();
            existingArticleIds.add(article.getId());
            item.setSystemQuantity(resolveSystemQuantity(agencyId, article));
            item.setPhysicalQuantity(null);
            item.setDifference(null);
            item.setStatus(InventoryItemStatus.PENDING);
            item.setReconciliationComment(null);
            item.setReconciledBy(null);
            item.setReconciledAt(null);
            item.setMarkAsDebt(false);
            item.setDebtCancelled(false);
        }

        Page<Articles> articlesPage = articlesRepository.findByState(State.ENABLED, Pageable.unpaged());
        for (Articles article : articlesPage.getContent()) {
            if (existingArticleIds.contains(article.getId())) {
                continue;
            }
            InventoryItem item = new InventoryItem();
            item.setInventory(inventory);
            item.setArticle(article);
            item.setSystemQuantity(resolveSystemQuantity(agencyId, article));
            item.setStatus(InventoryItemStatus.PENDING);
            inventory.addItem(item);
        }

        inventory.setStatus(InventoryStatus.IN_PROGRESS);
        return update(inventory);
    }

    private InventoryItemDto toInventoryItemDto(InventoryItem item) {
        InventoryItemDto dto = new InventoryItemDto();
        dto.setId(item.getId());
        dto.setInventoryId(item.getInventory().getId());
        dto.setArticleId(item.getArticle().getId());
        dto.setArticleName(item.getArticle().getName());
        dto.setArticleMarque(item.getArticle().getMarque());
        dto.setArticleModel(item.getArticle().getModel());
        dto.setArticleType(item.getArticle().getType());
        dto.setSystemQuantity(item.getSystemQuantity());
        dto.setPhysicalQuantity(item.getPhysicalQuantity());
        dto.setDifference(item.getDifference());
        dto.setStatus(item.getStatus());
        dto.setReconciliationComment(item.getReconciliationComment());
        dto.setReconciledBy(item.getReconciledBy());
        dto.setReconciledAt(item.getReconciledAt());
        dto.setMarkAsDebt(item.getMarkAsDebt());
        dto.setDebtCancelled(item.getDebtCancelled());
        return dto;
    }

    public InventoryDto toInventoryDto(Inventory inventory) {
        InventoryDto dto = new InventoryDto();
        dto.setId(inventory.getId());
        dto.setInventoryDate(inventory.getInventoryDate());
        dto.setStatus(inventory.getStatus());
        dto.setCreatedByUser(inventory.getCreatedByUser());
        dto.setCompletedAt(inventory.getCompletedAt());
        dto.setItemCount(inventoryItemRepository.countByInventoryId(inventory.getId()));
        dto.setDiscrepancyCount(inventoryItemRepository.countDiscrepanciesByInventoryId(inventory.getId()));
        if (inventory.getItems() != null && !inventory.getItems().isEmpty()) {
            List<InventoryItemDto> items = inventory.getItems().stream()
                    .map(this::toInventoryItemDto)
                    .collect(Collectors.toList());
            dto.setItems(items);
        }
        return dto;
    }

    public InventoryDto toInventoryDtoWithoutItems(Inventory inventory) {
        InventoryDto dto = toInventoryDto(inventory);
        dto.setItems(null);
        return dto;
    }
}

