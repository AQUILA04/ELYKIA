package com.optimize.elykia.tontine.application;

import com.optimize.elykia.inventory.application.StockMovementService;
import com.optimize.elykia.inventory.application.StockValuationFacade;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.service.GenericService;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.inventory.web.dto.ArticleHistoryContext;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.tontine.domain.StockTontineReturn;
import com.optimize.elykia.tontine.domain.StockTontineReturnItem;
import com.optimize.elykia.inventory.domain.ArticleStockLotSourceType;
import com.optimize.elykia.inventory.domain.MovementType;
import com.optimize.elykia.inventory.domain.StockHistoryReferenceType;
import com.optimize.elykia.sale.domain.StockReturnStatus;
import com.optimize.elykia.tontine.infrastructure.persistence.StockTontineReturnRepository;
import com.optimize.elykia.inventory.application.ArticlesService;
import com.optimize.elykia.inventory.application.InventoryWarehouseGuard;
import com.optimize.elykia.shared.security.UserProfilConstant;
import com.optimize.elykia.tontine.domain.ArticleSortOrder;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.elykia.tontine.web.dto.StockTontineReturnListDto;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * @deprecated Remplacé par {@code com.optimize.elykia.commercialstock.application.CommercialStockRequestService} (retours unifiés).
 */
@Deprecated(since = "2.16.0", forRemoval = true)
@Service
@Transactional
public class StockTontineReturnService extends GenericService<StockTontineReturn, Long> {

    private final UserService userService;
    private final TontineStockService tontineStockService;
    private final ApplicationEventPublisher eventPublisher;
    private final ArticlesService articlesService;
    private final StockMovementService stockMovementService;
    private final StockValuationFacade stockValuationFacade;
    private InventoryWarehouseGuard inventoryWarehouseGuard;
    private com.optimize.elykia.commercialstock.api.CommercialStockRequestFacade commercialStockRequestFacade;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setCommercialStockRequestFacade(
            com.optimize.elykia.commercialstock.api.CommercialStockRequestFacade commercialStockRequestFacade) {
        this.commercialStockRequestFacade = commercialStockRequestFacade;
    }

    private void syncUnifiedReturn(StockTontineReturn stockReturn) {
        if (commercialStockRequestFacade == null || stockReturn == null || stockReturn.getId() == null) {
            return;
        }
        try {
            List<com.optimize.elykia.commercialstock.api.CommercialStockRequestFacade.RequestLineInput> lines =
                    stockReturn.getItems() == null ? List.of()
                            : stockReturn.getItems().stream()
                            .filter(i -> i.getArticle() != null && i.getArticle().getId() != null && i.getQuantity() != null && i.getQuantity() > 0)
                            .map(i -> new com.optimize.elykia.commercialstock.api.CommercialStockRequestFacade.RequestLineInput(
                                    i.getArticle().getId(),
                                    i.getQuantity(),
                                    i.getArticle().getSellingPrice(),
                                    i.getArticle().getPurchasePrice()))
                            .toList();
            com.optimize.elykia.commercialstock.api.CommercialStockReturnStatus unifiedStatus =
                    stockReturn.getStatus() == StockReturnStatus.RECEIVED
                            ? com.optimize.elykia.commercialstock.api.CommercialStockReturnStatus.VALIDATED
                            : com.optimize.elykia.commercialstock.api.CommercialStockReturnStatus.valueOf(stockReturn.getStatus().name());
            commercialStockRequestFacade.syncLegacyReturnState(
                    stockReturn.getId(),
                    com.optimize.elykia.commercialstock.api.StockActivityType.TONTINE,
                    "RET-TONTINE-" + stockReturn.getId(),
                    stockReturn.getAgencyId(),
                    stockReturn.getCommercialUsername(),
                    unifiedStatus,
                    stockReturn.getReturnDate(),
                    stockReturn.getReceivedDate(),
                    stockReturn.getReceivedBy(),
                    stockReturn.getComment(),
                    lines);
        } catch (Exception ignored) {
        }
    }

    @org.springframework.beans.factory.annotation.Autowired
    public void setInventoryWarehouseGuard(InventoryWarehouseGuard inventoryWarehouseGuard) {
        this.inventoryWarehouseGuard = inventoryWarehouseGuard;
    }

    private void assertWarehouseStockMutable() {
        if (inventoryWarehouseGuard != null) {
            inventoryWarehouseGuard.assertWarehouseStockMutable();
        }
    }

    protected StockTontineReturnService(StockTontineReturnRepository repository,
            UserService userService,
            TontineStockService tontineStockService,
            ApplicationEventPublisher eventPublisher,
            ArticlesService articlesService,
            StockMovementService stockMovementService,
            StockValuationFacade stockValuationFacade) {
        super(repository);
        this.userService = userService;
        this.tontineStockService = tontineStockService;
        this.eventPublisher = eventPublisher;
        this.articlesService = articlesService;
        this.stockMovementService = stockMovementService;
        this.stockValuationFacade = stockValuationFacade;
    }

    public StockTontineReturn save(StockTontineReturn entity) {
        if (entity.getId() == null) {
            entity.setReturnDate(LocalDate.now());
            User currentUser = userService.getCurrentUser();
            boolean isStoreKeeper = currentUser.is(UserProfilConstant.MAGASINIER)
                    || currentUser.is(UserProfilConstant.ADMIN)
                    || currentUser.is(UserProfilConstant.GESTIONNAIRE)
                    || currentUser.is(UserProfilConstant.SU);

            if (isStoreKeeper) {
                if (entity.getCollector() == null) {
                    entity.setCollector(userService.getCurrentUser().getUsername());
                }
                entity.setStatus(StockReturnStatus.RECEIVED);
                entity.setReceivedDate(LocalDate.now());
                entity.setReceivedBy(userService.getCurrentUser().getUsername());
            } else {
                entity.setCollector(userService.getCurrentUser().getUsername());
                entity.setStatus(StockReturnStatus.CREATED);
            }

            entity.getItems().forEach(item -> item.setStockTontineReturn(entity));

            if (isStoreKeeper) {
                assertWarehouseStockMutable();
            }

            StockTontineReturn saved = super.create(entity);
            syncUnifiedReturn(saved != null ? saved : entity);

            if (isStoreKeeper) {
                processValidationLogic(saved);
                reintegrateToWarehouse(saved, currentUser.getUsername(), "Retour tontine ", null);
            }

            return saved;
        }
        StockTontineReturn saved = super.create(entity);
        syncUnifiedReturn(saved != null ? saved : entity);
        return saved;
    }

    /**
     * Retour tontine forcé + validation. Si {@code reintegrateToWarehouse},
     * réintègre le stock magasin (chemin réalignement prix uniquement).
     */
    public StockTontineReturn createAndValidateForPriceRealignment(
            String collector, Articles article, int quantity, String comment, boolean reintegrateToWarehouse) {
        if (reintegrateToWarehouse) {
            assertWarehouseStockMutable();
        }
        if (quantity <= 0) {
            throw new CustomValidationException("Quantité de retour tontine invalide pour le réalignement de prix.");
        }
        User currentUser = userService.getCurrentUser();
        String actingUsername = currentUser != null ? currentUser.getUsername() : "system";

        StockTontineReturn entity = new StockTontineReturn();
        entity.setCollector(collector);
        entity.setComment(comment);
        entity.setReturnDate(LocalDate.now());
        entity.setStatus(StockReturnStatus.RECEIVED);
        entity.setReceivedDate(LocalDate.now());
        entity.setReceivedBy(actingUsername);

        StockTontineReturnItem item = new StockTontineReturnItem();
        item.setArticle(article);
        item.setQuantity(quantity);
        entity.addItem(item);

        StockTontineReturn saved = super.create(entity);
        processValidationLogic(saved);
        syncUnifiedReturn(saved != null ? saved : entity);

        if (reintegrateToWarehouse) {
            reintegrateToWarehouse(saved, actingUsername, "Réalignement prix — retour tontine ", null);
        }
        return saved;
    }

    public StockTontineReturn validate(Long id) {
        return validate(id, null);
    }

    /** Voir {@code StockReturnService#validateReturn(Long, java.util.Map)} : plafond d'entrée au magasin par article. */
    public StockTontineReturn validate(Long id, java.util.Map<Long, Integer> warehouseQuantities) {
        StockTontineReturn returnRequest = getByIdForValidation(id);
        if (returnRequest.getStatus() != StockReturnStatus.CREATED) {
            throw new CustomValidationException("Seuls les retours au statut CREATED peuvent être validés.");
        }

        assertWarehouseStockMutable();
        processValidationLogic(returnRequest);
        String validator = userService.getCurrentUser().getUsername();
        reintegrateToWarehouse(returnRequest, validator, "Retour tontine ",
                warehouseQuantities != null ? new java.util.HashMap<>(warehouseQuantities) : null);

        returnRequest.setStatus(StockReturnStatus.RECEIVED);
        returnRequest.setReceivedDate(LocalDate.now());
        returnRequest.setReceivedBy(userService.getCurrentUser().getUsername());
        StockTontineReturn saved = update(returnRequest);
        syncUnifiedReturn(saved != null ? saved : returnRequest);
        return saved;
    }

    public void cancelReturn(Long returnId) {
        StockTontineReturn returnRequest = getById(returnId);
        User currentUser = userService.getCurrentUser();

        if (returnRequest.getStatus() != StockReturnStatus.CREATED) {
            throw new CustomValidationException("Seuls les retours au statut CREATED peuvent être annulés.");
        }

        boolean isCreator = returnRequest.getCollector().equals(currentUser.getUsername());
        boolean isStoreKeeper = currentUser.is(UserProfilConstant.MAGASINIER) || currentUser.is(UserProfilConstant.ADMIN);

        if (!isCreator && !isStoreKeeper) {
             throw new CustomValidationException("Vous n'avez pas le droit d'annuler ce retour.");
        }

        returnRequest.setStatus(StockReturnStatus.CANCELLED);
        returnRequest.setCanceledDate(LocalDate.now());
        returnRequest.setCanceledBy(userService.getCurrentUser().getUsername());
        StockTontineReturn saved = super.update(returnRequest);
        syncUnifiedReturn(saved != null ? saved : returnRequest);
    }

    public void refuseReturn(Long returnId) {
        StockTontineReturn returnRequest = getById(returnId);
        User currentUser = userService.getCurrentUser();

        if (returnRequest.getStatus() != StockReturnStatus.CREATED) {
             throw new CustomValidationException("Seuls les retours au statut CREATED peuvent être refusés.");
        }

        boolean isStoreKeeper = currentUser.is(UserProfilConstant.MAGASINIER) || currentUser.is(UserProfilConstant.ADMIN);

        if (!isStoreKeeper) {
            throw new CustomValidationException("Vous n'avez pas le droit de refuser ce retour.");
        }

        returnRequest.setStatus(StockReturnStatus.REFUSED);
        returnRequest.setCanceledDate(LocalDate.now());
        returnRequest.setCanceledBy(userService.getCurrentUser().getUsername());
        StockTontineReturn saved = super.update(returnRequest);
        syncUnifiedReturn(saved != null ? saved : returnRequest);
    }

    private void processValidationLogic(StockTontineReturn returnRequest) {
        tontineStockService.processStockReturn(returnRequest);
        super.update(returnRequest);

        double totalAmount = returnRequest.getItems().stream()
                .mapToDouble(item -> item.getQuantity() * item.getArticle().getSellingPrice())
                .sum();
        int totalArticles = returnRequest.getItems().stream()
                .mapToInt(item -> item.getQuantity() != null ? item.getQuantity() : 0)
                .sum();

        eventPublisher.publishEvent(new com.optimize.elykia.tontine.event.StockTontineReturnedEvent(
                this,
                totalAmount,
                returnRequest.getCollector(),
                returnRequest.getId(),
                totalArticles));
    }

    private void reintegrateToWarehouse(StockTontineReturn stockReturn, String actingUsername, String reasonPrefix,
            java.util.Map<Long, Integer> remaining) {
        stockValuationFacade.lockAndIsFifoEnabled();

        for (StockTontineReturnItem item : stockReturn.getItems()) {
            int quantity = warehouseQuantity(remaining, item.getArticle().getId(), item.getQuantity());
            if (quantity <= 0) {
                continue;
            }
            Articles article = articlesService.getById(item.getArticle().getId());
            double returnUnitCost = article.getPurchasePrice();

            if (warehouseStockPort == null) {
                throw new IllegalStateException("Le moteur de stock magasin est indisponible.");
            }
            warehouseStockPort.enterStockWithFifo(
                    stockReturn.getAgencyId(),
                    article.getId(),
                    quantity,
                    returnUnitCost,
                    "RETOUR_TONTINE",
                    "STOCK_TONTINE_RETURN",
                    stockReturn.getId(),
                    "RET-TON-" + stockReturn.getId(),
                    stockReturn.getCollector(),
                    reasonPrefix + stockReturn.getId(),
                    actingUsername);
        }
    }

    /** Reste du plafond d'entrée au magasin pour l'article, consommé ligne après ligne ({@code null} : sans plafond). */
    private static int warehouseQuantity(java.util.Map<Long, Integer> remaining, Long articleId, int lineQuantity) {
        if (remaining == null) {
            return lineQuantity;
        }
        int left = remaining.getOrDefault(articleId, 0);
        int qty = Math.max(0, Math.min(lineQuantity, left));
        remaining.put(articleId, left - qty);
        return qty;
    }

    private com.optimize.elykia.inventory.api.WarehouseStockPort warehouseStockPort;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setWarehouseStockPort(com.optimize.elykia.inventory.api.WarehouseStockPort warehouseStockPort) {
        this.warehouseStockPort = warehouseStockPort;
    }

    @Override
    public StockTontineReturn getById(Long id) {
        return ((StockTontineReturnRepository) getRepository()).findByIdWithItems(id)
                .orElseThrow(() -> new ResourceNotFoundException("resource.not.found"));
    }

    private StockTontineReturn getByIdForValidation(Long id) {
        return ((StockTontineReturnRepository) getRepository()).findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("resource.not.found"));
    }

    public List<StockTontineReturnItem> getItemsById(Long id) {
        StockTontineReturn stockReturn = getById(id);
        return stockReturn.getItems().stream()
                .sorted(ArticleSortOrder.forStockTontineReturnItems())
                .toList();
    }

    public Page<StockTontineReturn> getByCollector(String collector, Pageable pageable) {
        return ((StockTontineReturnRepository) getRepository()).findByCollector(collector, pageable);
    }

    public Page<StockTontineReturnListDto> getAll(String collector, LocalDate startDate, LocalDate endDate, Pageable pageable) {
        StockTontineReturnRepository repo = (StockTontineReturnRepository) getRepository();
        String effectiveCollector = resolveCollector(collector);
        return repo.findFilteredList(effectiveCollector, startDate, endDate, resolveVisibleStatuses(), pageable);
    }

    public com.optimize.elykia.sale.web.dto.StockReturnKpiDto getKpis(String collector, LocalDate startDate, LocalDate endDate) {
        StockTontineReturnRepository repo = (StockTontineReturnRepository) getRepository();
        String effectiveCollector = resolveCollector(collector);
        List<Object[]> counts = repo.countByStatusFiltered(effectiveCollector, startDate, endDate, resolveVisibleStatuses());

        long pending = 0;
        long received = 0;
        long cancelledRefused = 0;

        for (Object[] row : counts) {
            StockReturnStatus status = (StockReturnStatus) row[0];
            long count = (Long) row[1];
            switch (status) {
                case CREATED -> pending = count;
                case RECEIVED -> received = count;
                case CANCELLED, REFUSED -> cancelledRefused += count;
                default -> { }
            }
        }

        return com.optimize.elykia.sale.web.dto.StockReturnKpiDto.builder()
                .total(pending + received + cancelledRefused)
                .pending(pending)
                .received(received)
                .cancelledRefused(cancelledRefused)
                .build();
    }

    private String resolveCollector(String collector) {
        if (collector != null && !collector.isEmpty()) {
            return collector;
        }
        User user = userService.getCurrentUser();
        if (user.is(UserProfilConstant.PROMOTER)) {
            return user.getUsername();
        }
        return null;
    }

    private List<StockReturnStatus> resolveVisibleStatuses() {
        return List.of(
                StockReturnStatus.CREATED,
                StockReturnStatus.RECEIVED,
                StockReturnStatus.CANCELLED,
                StockReturnStatus.REFUSED);
    }

    /** @deprecated use {@link #getAll(String, LocalDate, LocalDate, Pageable)} */
    public Page<StockTontineReturnListDto> getAll(String collector, Pageable pageable) {
        return getAll(collector, null, null, pageable);
    }
}
