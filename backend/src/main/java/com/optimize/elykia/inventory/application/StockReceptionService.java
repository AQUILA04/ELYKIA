package com.optimize.elykia.inventory.application;

import com.optimize.common.entities.service.GenericService;
import com.optimize.common.securities.models.User;
import com.optimize.elykia.inventory.api.SupplyExpensePort;
import com.optimize.elykia.inventory.domain.ArticleCatalogSortOrder;
import com.optimize.elykia.inventory.web.dto.ArticleSalePackDto;
import com.optimize.elykia.inventory.web.dto.StockEntry;
import com.optimize.elykia.inventory.web.dto.StockReceptionDto;
import com.optimize.elykia.inventory.web.dto.StockReceptionItemDto;
import com.optimize.elykia.inventory.web.dto.StockReceptionListDto;
import com.optimize.elykia.inventory.web.dto.StockReceptionValidateRequest;
import com.optimize.elykia.inventory.web.dto.StockReceptionsDailyPdfDto;
import com.optimize.elykia.inventory.web.dto.PackagingEntryResolution;
import com.optimize.elykia.inventory.domain.ArticleHistory;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.domain.StockReception;
import com.optimize.elykia.inventory.domain.StockReceptionItem;
import com.optimize.elykia.inventory.domain.ArticleStockLotSourceType;
import com.optimize.elykia.inventory.domain.ReceptionStatus;
import com.optimize.elykia.inventory.domain.StockEntryPackagingMode;
import com.optimize.elykia.inventory.domain.StockHistoryReferenceType;
import com.optimize.elykia.inventory.web.mapper.StockReceptionMapper;
import com.optimize.elykia.inventory.infrastructure.persistence.StockReceptionItemRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockReceptionRepository;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import com.optimize.elykia.shared.security.UserProfilConstant;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.security.services.UserService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class StockReceptionService extends GenericService<StockReception, Long> {

    private final StockReceptionMapper mapper;
    private final StockValuationFacade stockValuationFacade;
    private final ArticlePackagingPricingService articlePackagingPricingService;
    private final ArticlesService articlesService;
    private final ArticleHistoryService articleHistoryService;
    private final SupplyExpensePort supplyExpensePort;
    private final UserService userService;
    private final StockReceptionItemRepository stockReceptionItemRepository;
    private InventoryWarehouseGuard inventoryWarehouseGuard;
    private WarehouseStockService warehouseStockService;

    @org.springframework.beans.factory.annotation.Autowired
    public void setInventoryWarehouseGuard(InventoryWarehouseGuard inventoryWarehouseGuard) {
        this.inventoryWarehouseGuard = inventoryWarehouseGuard;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setWarehouseStockService(WarehouseStockService warehouseStockService) {
        this.warehouseStockService = warehouseStockService;
    }

    private void assertWarehouseStockMutable() {
        if (inventoryWarehouseGuard != null) {
            inventoryWarehouseGuard.assertWarehouseStockMutable();
        }
    }

    public StockReceptionService(
            StockReceptionRepository repository,
            StockReceptionMapper mapper,
            StockValuationFacade stockValuationFacade,
            ArticlePackagingPricingService articlePackagingPricingService,
            ArticlesService articlesService,
            ArticleHistoryService articleHistoryService,
            SupplyExpensePort supplyExpensePort,
            UserService userService,
            StockReceptionItemRepository stockReceptionItemRepository) {
        super(repository);
        this.mapper = mapper;
        this.stockValuationFacade = stockValuationFacade;
        this.articlePackagingPricingService = articlePackagingPricingService;
        this.articlesService = articlesService;
        this.articleHistoryService = articleHistoryService;
        this.supplyExpensePort = supplyExpensePort;
        this.userService = userService;
        this.stockReceptionItemRepository = stockReceptionItemRepository;
    }

    public Page<StockReceptionListDto> getAllReceptions(
            LocalDate startDate,
            LocalDate endDate,
            ReceptionStatus status,
            Pageable pageable) {
        StockReceptionRepository repository = (StockReceptionRepository) getRepository();
        if (startDate != null && endDate != null) {
            return repository.findListByReceptionDateBetween(startDate, endDate, status, pageable);
        }
        return repository.findAllList(status, pageable);
    }

    public Page<StockReceptionListDto> searchReceptions(
            String reference,
            LocalDate receptionDate,
            ReceptionStatus status,
            Pageable pageable) {
        StockReceptionRepository repository = (StockReceptionRepository) getRepository();
        if (reference != null && !reference.isEmpty() && receptionDate != null) {
            return repository.findListByReferenceContainingIgnoreCaseAndReceptionDate(reference, receptionDate, status, pageable);
        }
        if (reference != null && !reference.isEmpty()) {
            return repository.findListByReferenceContainingIgnoreCase(reference, status, pageable);
        }
        if (receptionDate != null) {
            return repository.findListByReceptionDate(receptionDate, status, pageable);
        }
        return repository.findAllList(status, pageable);
    }

    public StockReceptionDto getReceptionById(Long id) {
        StockReception reception = getById(id);
        return mapper.toDto(reception);
    }

    public StockReceptionDto getReceptionByIdWithItems(Long id) {
        StockReception reception = ((StockReceptionRepository) getRepository()).findByIdWithItems(id)
                .orElseThrow(() -> new ResourceNotFoundException("resource.not.found"));
        StockReceptionDto dto = mapper.toDto(reception);
        boolean enrichCatalog = shouldEnrichCatalogDefaults(reception);
        LinkedHashSet<StockReceptionItemDto> sortedItems = reception.getItems().stream()
                .sorted(ArticleCatalogSortOrder.forStockReceptionItems())
                .map(item -> toItemDtoPossiblyEnriched(item, enrichCatalog))
                .map(this::redactItemPurchasePricesIfNeeded)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        dto.setItems(sortedItems);
        return dto;
    }

    public Page<StockReceptionItemDto> getReceptionItemsById(Long id, Pageable pageable) {
        StockReception reception = getById(id);
        boolean enrichCatalog = shouldEnrichCatalogDefaults(reception);
        return stockReceptionItemRepository
                .findByStockReceptionIdSorted(id, pageable)
                .map(item -> toItemDtoPossiblyEnriched(item, enrichCatalog))
                .map(this::redactItemPurchasePricesIfNeeded);
    }

    /**
     * Builds a daily PDF context: all receptions of {@code date}, quantities aggregated by article,
     * plus the sum of reception total amounts for the day.
     */
    public StockReceptionsDailyPdfDto buildDailyReceptionsPdf(LocalDate date) {
        List<StockReception> receptions = ((StockReceptionRepository) getRepository())
                .findAllByReceptionDateWithItems(date);
        if (receptions.isEmpty()) {
            throw new ResourceNotFoundException("Aucune entrée de stock pour la date sélectionnée.");
        }

        Map<Long, Integer> quantityByArticle = new LinkedHashMap<>();
        Map<Long, Articles> articlesById = new LinkedHashMap<>();
        double dayTotal = 0.0;

        for (StockReception reception : receptions) {
            if (reception.getTotalAmount() != null) {
                dayTotal += reception.getTotalAmount();
            }
            if (reception.getItems() == null) {
                continue;
            }
            for (StockReceptionItem item : reception.getItems()) {
                Articles article = item.getArticle();
                if (article == null) {
                    continue;
                }
                int qty = item.getQuantity() != null ? item.getQuantity() : 0;
                quantityByArticle.merge(article.getId(), qty, Integer::sum);
                articlesById.putIfAbsent(article.getId(), article);
            }
        }

        List<StockReceptionsDailyPdfDto.DailyItem> items = articlesById.values().stream()
                .sorted(ArticleCatalogSortOrder.byTypeMarqueModelName())
                .map(article -> StockReceptionsDailyPdfDto.DailyItem.builder()
                        .articleId(article.getId())
                        .articleName(resolveArticleDisplayName(article))
                        .quantity(quantityByArticle.getOrDefault(article.getId(), 0))
                        .build())
                .collect(Collectors.toList());

        return StockReceptionsDailyPdfDto.builder()
                .receptionDate(date)
                .dayTotalAmount(dayTotal)
                .items(items)
                .build();
    }

    private String resolveArticleDisplayName(Articles article) {
        if (article == null) {
            return "—";
        }
        String commercial = article.getCommercialName() != null ? article.getCommercialName() : "";
        String name = article.getName() != null ? article.getName() : "";
        String full = (commercial + " " + name).trim();
        return full.isEmpty() ? "—" : full;
    }

    private StockReceptionItemDto toItemDtoPossiblyEnriched(StockReceptionItem item, boolean enrichCatalog) {
        StockReceptionItemDto dto = mapper.toItemDto(item);
        if (enrichCatalog && item.getArticle() != null) {
            Articles article = item.getArticle();
            dto.setCatalogPurchasePrice(article.getPurchasePrice());
            dto.setCatalogWholesalePurchasePrice(article.getWholesalePurchasePrice());
            dto.setCatalogHalfWholesalePurchasePrice(article.getHalfWholesalePurchasePrice());
            dto.setCatalogSellingPrice(article.getSellingPrice());
            dto.setCatalogWholesaleSalePrice(article.getWholesaleSalePrice());
            dto.setCatalogHalfWholesaleSalePrice(article.getHalfWholesaleSalePrice());
        }
        return dto;
    }

    private boolean shouldEnrichCatalogDefaults(StockReception reception) {
        return reception != null
                && ReceptionStatus.PENDING.equals(reception.getStatus())
                && stockValuationFacade.isFifoEnabled()
                && canShowPurchasePrice();
    }

    private StockReceptionItemDto redactItemPurchasePricesIfNeeded(StockReceptionItemDto item) {
        if (canShowPurchasePrice()) {
            return item;
        }
        item.setUnitPrice(null);
        item.setTotalPrice(null);
        item.setPackagePrice(null);
        item.setCatalogPurchasePrice(null);
        item.setCatalogWholesalePurchasePrice(null);
        item.setCatalogHalfWholesalePurchasePrice(null);
        return item;
    }

    private boolean canShowPurchasePrice() {
        User currentUser = userService.getCurrentUser();
        if (currentUser == null || currentUser.getPermissions() == null) {
            return false;
        }
        return currentUser.getPermissions().stream()
                .anyMatch(p -> UserPermissionConstant.SHOW_PURCHASE_PRICE.equals(p.getName()));
    }

    @Transactional
    public StockReceptionDto validateReception(Long id, StockReceptionValidateRequest request) {
        assertWarehouseStockMutable();
        stockValuationFacade.lockAndIsFifoEnabled();

        StockReception reception = ((StockReceptionRepository) getRepository()).findByIdWithItems(id)
                .orElseThrow(() -> new ResourceNotFoundException("resource.not.found"));

        if (reception.getStatus() != ReceptionStatus.PENDING) {
            throw new CustomValidationException("Seules les réceptions en attente peuvent être validées.");
        }

        User currentUser = userService.getCurrentUser();
        assertManagerOrAdmin(currentUser);

        if (stockValuationFacade.isFifoEnabled()) {
            applyFifoValidationPrices(reception, request);
        }

        applyStockReception(reception, currentUser.getUsername());

        reception.setStatus(ReceptionStatus.VALIDATED);
        reception.setValidatedBy(currentUser.getUsername());
        reception.setValidatedAt(LocalDateTime.now());
        update(reception);

        return mapper.toDto(reception);
    }

    /**
     * Applique les prix de validation FIFO. Un prix présent dans le body est la source de vérité
     * exacte (jamais écrasé par le catalogue). Le catalogue ne sert que de filet si la ligne
     * est absente du body.
     */
    void applyFifoValidationPrices(StockReception reception, StockReceptionValidateRequest request) {
        Map<Long, StockReceptionValidateRequest.Line> linesByItemId = new HashMap<>();
        if (request != null && request.getItems() != null) {
            for (StockReceptionValidateRequest.Line line : request.getItems()) {
                if (line != null && line.getItemId() != null) {
                    linesByItemId.put(line.getItemId(), line);
                }
            }
        }

        double totalAmount = 0.0;
        for (StockReceptionItem item : reception.getItems()) {
            Articles article = articlesService.getById(item.getArticle().getId());
            StockReceptionValidateRequest.Line line = linesByItemId.get(item.getId());
            StockEntry entry = buildFifoValidationEntry(item, article, line);
            PackagingEntryResolution resolved = articlePackagingPricingService.resolveFifoEntry(article, entry);

            if (item.getQuantity() != null && item.getQuantity() != resolved.quantity()) {
                throw new CustomValidationException(
                        "La quantité de la ligne ne correspond pas au packaging de la réception pour l'article "
                                + article.getCommercialName() + ".");
            }

            item.setQuantity(resolved.quantity());
            item.setUnitPrice(resolved.unitPrice());
            item.setTotalPrice(resolved.totalPrice());
            item.setEntryPackagingMode(resolved.entryPackagingMode());
            item.setPackageCount(resolved.packageCount());
            item.setPackagePrice(resolved.packagePrice());
            item.setPackagingTypeSnapshot(resolved.packagingTypeSnapshot());
            item.setUnitsPerPackageSnapshot(resolved.unitsPerPackageSnapshot());
            applySaleSnapshot(item, line);
            totalAmount += resolved.totalPrice();
        }
        reception.setTotalAmount(totalAmount);
    }

    private StockEntry buildFifoValidationEntry(
            StockReceptionItem item,
            Articles article,
            StockReceptionValidateRequest.Line line) {
        StockEntryPackagingMode mode = item.getEntryPackagingMode() != null
                ? item.getEntryPackagingMode()
                : StockEntryPackagingMode.UNIT;

        StockEntry entry = new StockEntry();
        entry.setArticleId(article.getId());
        entry.setEntryPackagingMode(mode);

        if (mode == StockEntryPackagingMode.UNIT) {
            entry.setQuantity(item.getQuantity());
            Double unitPrice = line != null ? line.getUnitPrice() : null;
            if (unitPrice == null || unitPrice <= 0) {
                unitPrice = article.getPurchasePrice();
            }
            entry.setUnitPrice(unitPrice);
            return entry;
        }

        entry.setPackageCount(item.getPackageCount());
        Double packagePrice = line != null ? line.getPackagePrice() : null;
        if (packagePrice == null || packagePrice <= 0) {
            packagePrice = resolveCatalogPackagePrice(article, mode, item);
        }
        entry.setPackagePrice(packagePrice);
        return entry;
    }

    private void applySaleSnapshot(StockReceptionItem item, StockReceptionValidateRequest.Line line) {
        if (line == null) {
            return;
        }
        if (line.getUnitSalePrice() != null) {
            item.setUnitSalePrice(line.getUnitSalePrice());
        }
        if (line.getWholesaleSalePrice() != null) {
            item.setWholesaleSalePrice(line.getWholesaleSalePrice());
        }
        if (line.getHalfWholesaleSalePrice() != null) {
            item.setHalfWholesaleSalePrice(line.getHalfWholesaleSalePrice());
        }
        if (line.getSalePacks() != null) {
            item.getSalePacks().clear();
            for (ArticleSalePackDto pack : line.getSalePacks()) {
                if (pack != null && pack.getQuantity() != null && pack.getSalePrice() != null) {
                    item.getSalePacks().add(new com.optimize.elykia.inventory.domain.ReceptionSalePack(
                            pack.getQuantity(), pack.getSalePrice()));
                }
            }
        }
    }

    private Double resolveCatalogPackagePrice(
            Articles article,
            StockEntryPackagingMode mode,
            StockReceptionItem item) {
        Integer unitsPerPackage = item.getUnitsPerPackageSnapshot() != null
                ? item.getUnitsPerPackageSnapshot()
                : article.getUnitsPerPackage();
        if (mode == StockEntryPackagingMode.WHOLESALE) {
            if (article.getWholesalePurchasePrice() != null && article.getWholesalePurchasePrice() > 0) {
                return article.getWholesalePurchasePrice();
            }
            if (unitsPerPackage != null && unitsPerPackage > 0 && article.getPurchasePrice() > 0) {
                return article.getPurchasePrice() * unitsPerPackage;
            }
        } else if (mode == StockEntryPackagingMode.HALF_WHOLESALE) {
            if (article.getHalfWholesalePurchasePrice() != null && article.getHalfWholesalePurchasePrice() > 0) {
                return article.getHalfWholesalePurchasePrice();
            }
            if (unitsPerPackage != null && unitsPerPackage >= 2 && article.getPurchasePrice() > 0) {
                Integer half = com.optimize.elykia.inventory.domain.ArticlePackagingRules.halfUnits(article);
                if (half == null) {
                    return null;
                }
                return article.getPurchasePrice() * half;
            }
        }
        return null;
    }

    @Transactional
    public StockReceptionDto refuseReception(Long id, String reason) {
        StockReception reception = getById(id);

        if (reception.getStatus() != ReceptionStatus.PENDING) {
            throw new CustomValidationException("Seules les réceptions en attente peuvent être refusées.");
        }

        User currentUser = userService.getCurrentUser();
        assertManagerOrAdmin(currentUser);

        reception.setStatus(ReceptionStatus.REFUSED);
        reception.setRefusedBy(currentUser.getUsername());
        reception.setRefusedAt(LocalDateTime.now());
        reception.setRefusalReason(reason);
        update(reception);

        return mapper.toDto(reception);
    }

    @Transactional
    public String cancelReception(Long id) {
        assertWarehouseStockMutable();
        stockValuationFacade.lockAndIsFifoEnabled();

        StockReception reception = ((StockReceptionRepository) getRepository()).findByIdWithItems(id)
                .orElseThrow(() -> new ResourceNotFoundException("resource.not.found"));

        if (ReceptionStatus.CANCELLED.equals(reception.getStatus())) {
            throw new CustomValidationException("Cette réception est déjà annulée.");
        }

        if (ReceptionStatus.REFUSED.equals(reception.getStatus())) {
            throw new CustomValidationException("Une réception refusée ne peut pas être annulée.");
        }

        User currentUser = userService.getCurrentUser();
        final String connectedUser = currentUser.getUsername();

        if (ReceptionStatus.PENDING.equals(reception.getStatus())) {
            assertCanCancelPending(reception, currentUser);
            reception.setStatus(ReceptionStatus.CANCELLED);
            reception.setCancelledBy(connectedUser);
            reception.setCancelledAt(LocalDateTime.now());
            update(reception);
            return "success:true";
        }

        if (ReceptionStatus.VALIDATED.equals(reception.getStatus())) {
            assertAdmin(currentUser);
            reverseValidatedReception(reception, connectedUser);
            reception.setStatus(ReceptionStatus.CANCELLED);
            reception.setCancelledBy(connectedUser);
            reception.setCancelledAt(LocalDateTime.now());
            update(reception);
            return "success:true";
        }

        throw new CustomValidationException("Statut de réception non pris en charge pour l'annulation.");
    }

    void applyStockReception(StockReception reception, String connectedUser) {
        StringBuilder descriptionBuilder = new StringBuilder();
        final boolean fifoEnabled = stockValuationFacade.lockAndIsFifoEnabled();
        double recalculatedTotal = 0.0;

        for (StockReceptionItem item : reception.getItems()) {
            Articles article = articlesService.getById(item.getArticle().getId());
            int quantity = item.getQuantity() != null ? item.getQuantity() : 0;
            double unitPrice;
            if (fifoEnabled) {
                unitPrice = item.getUnitPrice() != null ? item.getUnitPrice() : 0.0;
            } else {
                unitPrice = article.getPurchasePrice();
                item.setUnitPrice(unitPrice);
                item.setTotalPrice(unitPrice * quantity);
            }

            StockEntry stockEntry = new StockEntry();
            stockEntry.setArticleId(article.getId());
            stockEntry.setQuantity(quantity);
            stockEntry.setUnitPrice(unitPrice);

            ArticleHistory articleHistory = ArticleHistory.buildEntryHistory(article, stockEntry, connectedUser);
            articleHistory.setBeneficiary(connectedUser);
            articleHistory.setReferenceType(StockHistoryReferenceType.STOCK_RECEPTION);
            articleHistory.setReferenceId(reception.getId());
            articleHistory.setReferenceLabel(reception.getReference());
            articleHistoryService.create(articleHistory);

            stockValuationFacade.registerEntry(
                    article,
                    quantity,
                    unitPrice,
                    ArticleStockLotSourceType.STOCK_RECEPTION,
                    item,
                    reception.getReceptionDate());

            // Avec le stock magasin, recordStockEntry() met à jour la position puis resynchronise le
            // compteur de l'article : l'incrémenter ici le compterait deux fois (première réception).
            if (warehouseStockService == null) {
                article.makeEntry(quantity);
            }
            if (fifoEnabled) {
                article.setPurchasePrice(unitPrice);
            }
            article.setLastRestockDate(LocalDate.now());
            articlesService.update(article);

            if (warehouseStockService != null) {
                warehouseStockService.recordStockEntry(
                        reception.getAgencyId(),
                        article,
                        quantity,
                        unitPrice,
                        "ENTREE",
                        "STOCK_RECEPTION",
                        reception.getId(),
                        reception.getReference(),
                        connectedUser,
                        "Réception fournisseur " + reception.getReference(),
                        connectedUser);
            }

            double totalLinePrice = unitPrice * quantity;
            recalculatedTotal += totalLinePrice;
            if (descriptionBuilder.length() > 0) {
                descriptionBuilder.append(" | ");
            }
            descriptionBuilder.append(article.getCommercialName())
                    .append(" ").append(article.getName())
                    .append(" Qte:").append(quantity)
                    .append(" PU:").append(unitPrice)
                    .append(" Total:").append(totalLinePrice);
        }

        reception.setTotalAmount(recalculatedTotal);

        if (reception.getTotalAmount() != null && reception.getTotalAmount() > 0) {
            supplyExpensePort.recordSupplyExpense(
                    reception.getTotalAmount(),
                    LocalDate.now(),
                    "Commande : " + descriptionBuilder,
                    "STOCK-" + System.currentTimeMillis());
        }
    }

    private void reverseValidatedReception(StockReception reception, String connectedUser) {
        validateStockAvailabilityForCancellation(reception);

        for (StockReceptionItem item : reception.getItems()) {
            stockValuationFacade.cancelEntry(item);

            Articles article = item.getArticle();

            ArticleHistory history = ArticleHistory.buildCancelReceptionHistory(
                    article, item.getQuantity(), connectedUser);
            history.setBeneficiary(connectedUser);
            history.setReferenceType(StockHistoryReferenceType.STOCK_RECEPTION);
            history.setReferenceId(reception.getId());
            history.setReferenceLabel(reception.getReference());
            articleHistoryService.create(history);

            if (warehouseStockService == null) {
                article.makeRelease(item.getQuantity());
                articlesService.update(article);
            }

            if (warehouseStockService != null) {
                warehouseStockService.recordStockRelease(
                        reception.getAgencyId(),
                        article,
                        item.getQuantity(),
                        0,
                        item.getUnitPrice(),
                        "CANCEL_RECEPTION",
                        "STOCK_RECEPTION",
                        reception.getId(),
                        reception.getReference(),
                        connectedUser,
                        "Annulation réception " + reception.getReference(),
                        connectedUser);
            }
        }

        if (reception.getTotalAmount() != null && reception.getTotalAmount() > 0) {
            supplyExpensePort.recordSupplyExpense(
                    -reception.getTotalAmount(),
                    LocalDate.now(),
                    "Annulation de la réception : " + reception.getReference(),
                    "CANCEL-STOCK-" + System.currentTimeMillis());
        }
    }

    private void assertManagerOrAdmin(User currentUser) {
        boolean isManagerOrAdmin = currentUser.is(UserProfilConstant.GESTIONNAIRE)
                || currentUser.is(UserProfilConstant.ADMIN);
        if (!isManagerOrAdmin) {
            throw new CustomValidationException("Vous n'avez pas le droit de valider ou refuser cette réception.");
        }
    }

    private void assertAdmin(User currentUser) {
        if (!currentUser.is(UserProfilConstant.ADMIN)) {
            throw new CustomValidationException("Seul un administrateur peut annuler une réception validée.");
        }
    }

    private void assertCanCancelPending(StockReception reception, User currentUser) {
        boolean isCreator = reception.getReceivedBy() != null
                && reception.getReceivedBy().equals(currentUser.getUsername());
        boolean isManagerOrAdmin = currentUser.is(UserProfilConstant.GESTIONNAIRE)
                || currentUser.is(UserProfilConstant.ADMIN);

        if (!isCreator && !isManagerOrAdmin) {
            throw new CustomValidationException("Vous n'avez pas le droit d'annuler cette réception en attente.");
        }
    }

    private void validateStockAvailabilityForCancellation(StockReception reception) {
        Map<Long, Integer> requiredQuantityByArticle = new HashMap<>();
        Map<Long, Articles> articlesById = new HashMap<>();

        for (StockReceptionItem item : reception.getItems()) {
            Articles article = item.getArticle();
            if (article == null || item.getQuantity() == null) {
                continue;
            }
            requiredQuantityByArticle.merge(article.getId(), item.getQuantity(), Integer::sum);
            articlesById.putIfAbsent(article.getId(), article);
        }

        List<String> insufficientArticles = new ArrayList<>();
        for (Map.Entry<Long, Integer> entry : requiredQuantityByArticle.entrySet()) {
            Articles article = articlesById.get(entry.getKey());
            int available = article.getStockQuantity() != null ? article.getStockQuantity() : 0;
            int required = entry.getValue();
            if (available < required) {
                insufficientArticles.add(
                        article.getCommercialName()
                                + " (disponible: "
                                + available
                                + ", requis: "
                                + required
                                + ")");
            }
        }

        if (!insufficientArticles.isEmpty()) {
            throw new CustomValidationException(
                    "Impossible d'annuler la réception : stock insuffisant pour les articles suivants : "
                            + String.join("; ", insufficientArticles));
        }
    }
}
