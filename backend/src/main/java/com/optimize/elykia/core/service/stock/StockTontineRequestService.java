package com.optimize.elykia.core.service.stock;

import com.optimize.elykia.core.service.report.UnitPriceVisibility;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.service.GenericService;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserPermission;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.core.dto.ArticleHistoryContext;
import com.optimize.elykia.core.entity.article.Articles;
import com.optimize.elykia.core.entity.stock.StockTontineRequest;
import com.optimize.elykia.core.entity.stock.StockTontineRequestItem;
import com.optimize.elykia.core.enumaration.ArticleStockLotMovementType;
import com.optimize.elykia.core.enumaration.MovementType;
import com.optimize.elykia.core.enumaration.OperationType;
import com.optimize.elykia.core.dto.stock.FifoConsumptionResult;
import com.optimize.elykia.core.enumaration.StockHistoryReferenceType;
import com.optimize.elykia.core.enumaration.StockRequestStatus;
import com.optimize.elykia.core.event.StockTontineRequestDeliveredEvent;
import com.optimize.elykia.core.event.TontineStockRequestValidatedEvent;
import com.optimize.elykia.core.repository.StockTontineRequestDeliveryLinkRepository;
import com.optimize.elykia.core.entity.stock.StockTontineRequestDeliveryLink;
import com.optimize.elykia.core.entity.tontine.TontineDelivery;
import com.optimize.elykia.core.repository.StockTontineRequestRepository;
import com.optimize.elykia.core.service.store.ArticlesService;
import com.optimize.elykia.core.service.store.InventoryWarehouseGuard;
import com.optimize.elykia.core.service.accounting.AccountingDayService;
import com.optimize.elykia.core.service.tontine.TontineStockService;
import com.optimize.elykia.core.util.TontineStockRequestSlices;
import com.optimize.elykia.core.util.UserPermissionConstant;
import com.optimize.elykia.core.util.UserProfilConstant;
import com.optimize.elykia.core.util.ArticleSortOrder;
import com.optimize.elykia.core.util.StockRequestDeliveryPricing;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.elykia.core.dto.stock.LinkedTontineOrderDto;
import com.optimize.elykia.core.dto.stock.TontineRequestCoverageDto;
import com.optimize.elykia.core.service.tontine.gap.TontineStockGapCalculator;
import com.optimize.elykia.core.service.tontine.gap.TontineStockGapQuery;
import com.optimize.elykia.core.dto.stock.StockTontineRequestListDto;
import com.optimize.elykia.core.entity.tontine.TontineMember;
import com.optimize.elykia.core.enumaration.TontineDeliveryOrderStatus;
import com.optimize.elykia.client.entity.Client;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import com.optimize.elykia.core.dto.StockRequestExportDTO;
import com.optimize.elykia.core.dto.PartialDeliveryResponseDTO;
import com.optimize.elykia.core.dto.StockExportPdfContextDto;
import com.optimize.elykia.core.service.report.PdfDocumentIdentity;
import com.optimize.elykia.core.service.report.PdfHtmlRenderer;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

@Service
@Transactional
public class StockTontineRequestService extends GenericService<StockTontineRequest, Long> {

    private final UserService userService;
    private final TontineStockService tontineStockService;
    private final ApplicationEventPublisher eventPublisher;
    private final ArticlesService articlesService;
    private final StockMovementService stockMovementService;
    private final StockValuationFacade stockValuationFacade;
    private final AccountingDayService accountingDayService;
    private final TemplateEngine templateEngine;
    private final PdfHtmlRenderer pdfHtmlRenderer;
    private InventoryWarehouseGuard inventoryWarehouseGuard;
    private StockTontineRequestDeliveryLinkRepository deliveryLinkRepository;
    private TontineStockGapQuery stockGapQuery;
    private com.optimize.elykia.core.service.tontine.TontineStockLayerService tontineStockLayerService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setTontineStockLayerService(
            com.optimize.elykia.core.service.tontine.TontineStockLayerService tontineStockLayerService) {
        this.tontineStockLayerService = tontineStockLayerService;
    }

    @org.springframework.beans.factory.annotation.Autowired
    public void setInventoryWarehouseGuard(InventoryWarehouseGuard inventoryWarehouseGuard) {
        this.inventoryWarehouseGuard = inventoryWarehouseGuard;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setDeliveryLinkRepository(StockTontineRequestDeliveryLinkRepository deliveryLinkRepository) {
        this.deliveryLinkRepository = deliveryLinkRepository;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setStockGapQuery(TontineStockGapQuery stockGapQuery) {
        this.stockGapQuery = stockGapQuery;
    }

    private void assertWarehouseStockMutable() {
        if (inventoryWarehouseGuard != null) {
            inventoryWarehouseGuard.assertWarehouseStockMutable();
        }
    }

    protected StockTontineRequestService(StockTontineRequestRepository repository,
            UserService userService,
            TontineStockService tontineStockService,
            ApplicationEventPublisher eventPublisher,
            ArticlesService articlesService,
            StockMovementService stockMovementService,
            StockValuationFacade stockValuationFacade,
            AccountingDayService accountingDayService,
            TemplateEngine templateEngine,
            PdfHtmlRenderer pdfHtmlRenderer) {
        super(repository);
        this.userService = userService;
        this.tontineStockService = tontineStockService;
        this.eventPublisher = eventPublisher;
        this.articlesService = articlesService;
        this.stockMovementService = stockMovementService;
        this.stockValuationFacade = stockValuationFacade;
        this.accountingDayService = accountingDayService;
        this.templateEngine = templateEngine;
        this.pdfHtmlRenderer = pdfHtmlRenderer;
    }

    public StockTontineRequest save(StockTontineRequest request) {
        boolean creating = request.getId() == null;
        // Si c'est une création (ID null)
        if (creating) {
            request.setStatus(StockRequestStatus.CREATED);
            request.setRequestDate(LocalDate.now());

            // Si le collector n'est pas défini, on prend l'utilisateur courant
            if (request.getCollector() == null) {
                request.setCollector(userService.getCurrentUser().getUsername());
            }

            double totalSale = 0;
            double totalPurchase = 0;

            // Initialisation des items
            for (StockTontineRequestItem item : request.getItems()) {
                Articles article = articlesService.getById(item.getArticle().getId());
                item.setArticle(article);
                item.setItemName(article.getCommercialName() + " " + article.getName());

                // Une ligne sans commande d'origine est saisie à la main : le client ne choisit ni
                // conditionnement ni montant, le prix repart du catalogue.
                TontineStockRequestSlices.clearManualSale(item);
                // Demande saisie à la main : prix unitaire catalogue.
                // Demande issue des commandes : le montant du conditionnement est déjà posé.
                if (!TontineStockRequestSlices.hasFrozenSale(item)
                        && (item.getUnitPrice() == null || item.getUnitPrice() == 0)) {
                    item.setUnitPrice(article.getSellingPrice());
                }
                if (item.getPurchasePrice() == null || item.getPurchasePrice() == 0) {
                    item.setPurchasePrice(article.getPurchasePrice());
                }
                if (item.getSaleLine() == null || item.getSaleLine().getSalePackMode() == null) {
                    TontineStockRequestSlices.refreshUnitValuation(item);
                } else {
                    TontineStockRequestSlices.refreshLineMargin(item);
                }

                item.setStockTontineRequest(request);

                totalSale += TontineStockRequestSlices.saleAmount(item);
                totalPurchase += (item.getPurchasePrice() != null ? item.getPurchasePrice() : 0.0) * item.getQuantity();
            }

            request.setTotalSalePrice(totalSale);
            request.setTotalPurchasePrice(totalPurchase);
        }

        StockTontineRequest saved = super.create(request);
        if (creating) {
            return assignReferenceFromId(saved);
        }
        return saved;
    }

    /**
     * Référence dérivée de l'identifiant IDENTITY déjà attribué par PostgreSQL
     * ({@code stock_tontine_request_id_seq}). On n'appelle pas {@code nextval} :
     * Hibernate consomme déjà la séquence à l'insert.
     */
    private StockTontineRequest assignReferenceFromId(StockTontineRequest request) {
        if (request.getId() == null) {
            throw new CustomValidationException("Impossible d'attribuer une référence à la demande de stock tontine.");
        }
        request.setReference(referenceFor(request.getId()));
        return update(request);
    }

    static String referenceFor(long id) {
        LocalDate nowRef = LocalDate.now();
        String year = String.format("%04d", nowRef.getYear());
        String month = String.format("%02d", nowRef.getMonthValue());
        String hexId = String.format("%08X", id);
        return "TRQ-" + year + "-" + month + "-" + hexId;
    }

    public StockTontineRequest validate(Long id) {
        StockTontineRequest request = getById(id);
        if (request.getStatus() != StockRequestStatus.CREATED) {
            throw new CustomValidationException("Seules les demandes au statut CREATED peuvent être validées.");
        }
        request.setStatus(StockRequestStatus.VALIDATED);
        request.setValidationDate(LocalDate.now());
        StockTontineRequest saved = update(request);
        StockTontineRequest result = saved != null ? saved : request;
        if (eventPublisher != null && result.getId() != null) {
            eventPublisher.publishEvent(new TontineStockRequestValidatedEvent(this, result.getId()));
        }
        return result;
    }

    /**
     * Demande tontine créée, validée et livrée pour réalignement de prix.
     * À appeler sous SecurityContext du gestionnaire (acting user).
     */
    public StockTontineRequest createValidateAndDeliverForPriceRealignment(
            String collector, Articles article, int quantity, String note) {
        assertWarehouseStockMutable();
        if (quantity <= 0) {
            throw new CustomValidationException("Quantité de sortie tontine invalide pour le réalignement de prix.");
        }
        StockTontineRequest request = new StockTontineRequest();
        request.setCollector(collector);
        request.setNote(note);
        StockTontineRequestItem item = new StockTontineRequestItem();
        item.setArticle(article);
        item.setQuantity(quantity);
        request.addItem(item);

        StockTontineRequest created = save(request);
        validate(created.getId());
        deliver(created.getId());
        return getById(created.getId());
    }

    public PartialDeliveryResponseDTO deliver(Long id) {
        assertWarehouseStockMutable();
        boolean fifoEnabled = stockValuationFacade.lockAndIsFifoEnabled();

        StockTontineRequest request = getByIdForDelivery(id);
        if (request.getStatus() != StockRequestStatus.VALIDATED) {
            throw new CustomValidationException("Seules les demandes au statut VALIDATED peuvent être livrées.");
        }

        User currentUser = userService.getCurrentUser();

        List<StockTontineRequestItem> deliverableItems = new ArrayList<>();
        List<StockTontineRequestItem> pendingRequestItems = new ArrayList<>();
        List<PartialDeliveryResponseDTO.DeliveredItemDTO> deliveredItemDTOs = new ArrayList<>();
        List<PartialDeliveryResponseDTO.PendingItemDTO> pendingItemDTOs = new ArrayList<>();

        // 1. Classification. Les colis partent entiers. Le stock disponible d'un article
        // est partagé entre ses lignes (gros, demi-gros, unité), les plus gros colis d'abord.
        // La taille est réalignée avant le tri : un demi-gros enregistré à 1 unité
        // doit repartir avec les vrais colis, pas après eux.
        for (StockTontineRequestItem item : request.getItems()) {
            if (item.getArticle() == null || item.getArticle().getId() == null) {
                continue;
            }
            Articles article = articlesService.getById(item.getArticle().getId());
            TontineStockRequestSlices.alignPackSize(item, article);
        }
        Map<Long, Integer> remainingByArticle = new HashMap<>();
        List<StockTontineRequestItem> orderedItems = new ArrayList<>(request.getItems());
        orderedItems.sort(TontineStockRequestSlices.deliveryOrder());
        for (StockTontineRequestItem item : orderedItems) {
            Articles article = articlesService.getById(item.getArticle().getId());
            int available = remainingByArticle.computeIfAbsent(article.getId(), articleId -> article.availableQuantity());
            int requested = item.getQuantity() == null ? 0 : item.getQuantity();
            int deliverUnits = TontineStockRequestSlices.deliverableUnits(item, available);
            remainingByArticle.put(article.getId(), available - deliverUnits);
            if (deliverUnits <= 0) {
                // Copie plutôt que déplacement : la ligne d'origine quitte la demande avec ses parts de commande.
                StockTontineRequestItem moved = TontineStockRequestSlices.pendingItem(
                        item, requested, TontineStockRequestSlices.saleAmount(item));
                request.removeItem(item);
                pendingRequestItems.add(moved);
                pendingItemDTOs.add(new PartialDeliveryResponseDTO.PendingItemDTO(
                        item.getItemName(), requested, 0.0, item.getUnitPrice()));
                continue;
            }
            if (deliverUnits < requested) {
                TontineStockRequestSlices.AmountSplit split = TontineStockRequestSlices.split(item, deliverUnits);
                StockTontineRequestItem pendingItem = TontineStockRequestSlices.pendingItem(
                        item, requested - deliverUnits, split.pending());
                TontineStockRequestSlices.shrinkToDelivered(item, deliverUnits, split.delivered());
                deliverableItems.add(item);
                deliveredItemDTOs.add(new PartialDeliveryResponseDTO.DeliveredItemDTO(
                        item.getItemName(), deliverUnits, item.getUnitPrice()));
                pendingRequestItems.add(pendingItem);
                pendingItemDTOs.add(new PartialDeliveryResponseDTO.PendingItemDTO(
                        item.getItemName(), requested - deliverUnits, (double) deliverUnits, pendingItem.getUnitPrice()));
            } else {
                deliverableItems.add(item);
                deliveredItemDTOs.add(new PartialDeliveryResponseDTO.DeliveredItemDTO(
                        item.getItemName(), requested, item.getUnitPrice()));
            }
        }

        if (deliverableItems.isEmpty()) {
            throw new CustomValidationException("Stock magasin insuffisant pour tous les articles.");
        }

        Map<Long, List<com.optimize.elykia.core.dto.stock.FifoLotSlice>> slicesByArticle = new HashMap<>();

        // 2. Procéder aux mouvements de sortie magasin
        for (StockTontineRequestItem item : deliverableItems) {
            Articles article = articlesService.getById(item.getArticle().getId());

            FifoConsumptionResult consumption = stockValuationFacade.consume(
                    article,
                    item.getQuantity(),
                    ArticleStockLotMovementType.WAREHOUSE_RELEASE,
                    "STOCK_TONTINE_REQUEST",
                    request.getId());

            stockMovementService.recordMovement(
                    article,
                    MovementType.RELEASE,
                    item.getQuantity(),
                    "Livraison Tontine " + request.getReference(),
                    currentUser.getUsername(),
                    null,
                    consumption.getAverageUnitCost(),
                    ArticleHistoryContext.withReference(
                            request.getCollector(),
                            StockHistoryReferenceType.STOCK_TONTINE_REQUEST,
                            request.getId(),
                            request.getReference()));

            article.makeRelease(item.getQuantity());
            articlesService.update(article);

            StockRequestDeliveryPricing.applyAtDelivery(
                    item,
                    article,
                    fifoEnabled,
                    consumption.getAverageUnitCost());
            if (consumption.getSlices() != null && !consumption.getSlices().isEmpty()) {
                slicesByArticle.merge(article.getId(), consumption.getSlices(), (current, incoming) -> {
                    List<com.optimize.elykia.core.dto.stock.FifoLotSlice> merged = new ArrayList<>(current);
                    merged.addAll(incoming);
                    return merged;
                });
            }
        }

        deliveredItemDTOs.clear();
        for (StockTontineRequestItem item : deliverableItems) {
            deliveredItemDTOs.add(new PartialDeliveryResponseDTO.DeliveredItemDTO(
                    item.getItemName(), item.getQuantity(), item.getUnitPrice()));
        }

        // update totals
        double totalSale = deliverableItems.stream().mapToDouble(TontineStockRequestSlices::saleAmount).sum();
        double totalPurchase = deliverableItems.stream().mapToDouble(i -> i.getQuantity() * (i.getPurchasePrice() != null ? i.getPurchasePrice() : 0.0)).sum();
        request.setTotalSalePrice(totalSale);
        request.setTotalPurchasePrice(totalPurchase);

        request.setDeliveryDate(LocalDate.now());
        // 3. Mise à jour du stock Tontine du commercial
        tontineStockService.processStockDelivery(request);
        if (tontineStockLayerService != null && request.getDeliveryDate() != null) {
            tontineStockLayerService.attach(
                    request.getCollector(),
                    request.getDeliveryDate().getYear(),
                    slicesByArticle);
        }

        request.setStatus(StockRequestStatus.DELIVERED);

        request.setAccountingDate(LocalDate.now());

        StockTontineRequest savedRequest = update(request);

        // Publication de l'événement pour le rapport journalier
        eventPublisher.publishEvent(new StockTontineRequestDeliveredEvent(
                this,
                savedRequest.getTotalSalePrice(),
                savedRequest.getCollector(),
                savedRequest.getReference()));

        PartialDeliveryResponseDTO response = new PartialDeliveryResponseDTO();
        response.setDeliveredRequestId(savedRequest.getId());
        response.setDeliveredRequestReference(savedRequest.getReference());
        response.setDeliveredItems(deliveredItemDTOs);

        if (pendingRequestItems.isEmpty()) {
            response.setDeliveryType(PartialDeliveryResponseDTO.DeliveryType.FULL);
            response.setPendingItems(new ArrayList<>());
        } else {
            response.setDeliveryType(PartialDeliveryResponseDTO.DeliveryType.PARTIAL);
            response.setPendingItems(pendingItemDTOs);

            // Create new pending request
            StockTontineRequest pendingRequest = new StockTontineRequest();
            pendingRequest.setCollector(request.getCollector());
            pendingRequest.setRequestDate(LocalDate.now());
            pendingRequest.setValidationDate(LocalDate.now());
            pendingRequest.setStatus(StockRequestStatus.VALIDATED);

            double pendTotalSale = 0.0;
            double pendTotalPurchase = 0.0;
            
            for (StockTontineRequestItem pi : pendingRequestItems) {
                pendingRequest.addItem(pi);
                pendTotalSale += TontineStockRequestSlices.saleAmount(pi);
                pendTotalPurchase += pi.getQuantity() * (pi.getPurchasePrice() != null ? pi.getPurchasePrice() : 0.0);
            }
            pendingRequest.setTotalSalePrice(pendTotalSale);
            pendingRequest.setTotalPurchasePrice(pendTotalPurchase);

            StockTontineRequest savedPending = assignReferenceFromId(update(pendingRequest));
            copyDeliveryLinks(request, savedPending);
            response.setPendingRequestId(savedPending.getId());
            response.setPendingRequestReference(savedPending.getReference());
        }

        return response;
    }

    public void cancelRequest(Long requestId) {
        StockTontineRequest request = getById(requestId);
        StockRequestStatus status = request.getStatus();
        if (status == StockRequestStatus.DELIVERED) {
            throw new CustomValidationException("Une demande déjà livrée ne peut pas être annulée.");
        }
        if (status != StockRequestStatus.CREATED && status != StockRequestStatus.VALIDATED) {
            throw new CustomValidationException("Cette demande ne peut pas être annulée.");
        }

        User currentUser = userService.getCurrentUser();
        if (status == StockRequestStatus.VALIDATED) {
            if (!hasPermission(currentUser, UserPermissionConstant.CANCEL_VALIDATED_STOCK_REQUEST)) {
                throw new CustomValidationException("Vous n'avez pas le droit d'annuler cette demande.");
            }
        } else {
            boolean isCreator = request.getCollector().equals(currentUser.getUsername());
            boolean isManager = currentUser.is(UserProfilConstant.GESTIONNAIRE) || currentUser.is(UserProfilConstant.ADMIN);
            if (!isCreator && !isManager) {
                throw new CustomValidationException("Vous n'avez pas le droit d'annuler cette demande.");
            }
        }

        request.setStatus(StockRequestStatus.CANCELLED);
        update(request);
    }

    /**
     * Annulation décidée par le système quand la commande d'origine change : la modification de la
     * commande a déjà été autorisée, aucun droit d'annulation n'est redemandé.
     */
    public void cancelBecauseOrderChanged(StockTontineRequest request) {
        StockRequestStatus status = request.getStatus();
        if (status != StockRequestStatus.CREATED && status != StockRequestStatus.VALIDATED) {
            throw new CustomValidationException("Cette demande ne peut pas être annulée.");
        }
        request.setStatus(StockRequestStatus.CANCELLED);
        update(request);
    }

    private static boolean hasPermission(User user, String permission) {
        if (user == null || user.getPermissions() == null) {
            return false;
        }
        return user.getPermissions().stream().map(UserPermission::getName).anyMatch(permission::equals);
    }

    public void refuseRequest(Long requestId) {
        StockTontineRequest request = getById(requestId);
        User currentUser = userService.getCurrentUser();

        if (request.getStatus() != StockRequestStatus.CREATED) {
             throw new CustomValidationException("Seules les demandes au statut CREATED peuvent être refusées.");
        }

        boolean isManagerOrSecretary = currentUser.is(UserProfilConstant.GESTIONNAIRE) || 
                                       currentUser.is(UserProfilConstant.SECRETARY) ||
                                       currentUser.is(UserProfilConstant.ADMIN);

        if (!isManagerOrSecretary) {
            throw new CustomValidationException("Vous n'avez pas le droit de refuser cette demande.");
        }

        request.setStatus(StockRequestStatus.REFUSED);
        update(request);
    }

    @Override
    public StockTontineRequest getById(Long id) {
        StockTontineRequest request = ((StockTontineRequestRepository) getRepository()).findByIdWithItems(id)
                .orElseThrow(() -> new ResourceNotFoundException("resource.not.found"));
        List<LinkedTontineOrderDto> orders = linkedOrders(id);
        request.setLinkedOrders(orders);
        request.setLinkedOrderReferences(orders.stream().map(LinkedTontineOrderDto::getReference).toList());
        request.setCoverage(coverage(request));
        return request;
    }

    private List<TontineRequestCoverageDto> coverage(StockTontineRequest request) {
        if (stockGapQuery == null || request.getId() == null) {
            return List.of();
        }
        Map<Long, Integer> requested = new HashMap<>();
        Map<Long, String> names = new HashMap<>();
        if (request.getItems() != null) {
            for (StockTontineRequestItem item : request.getItems()) {
                if (item.getArticle() == null || item.getArticle().getId() == null) {
                    continue;
                }
                long articleId = item.getArticle().getId();
                requested.merge(articleId, item.getQuantity() == null ? 0 : item.getQuantity(), Integer::sum);
                if (item.getItemName() != null && !item.getItemName().isBlank()) {
                    names.putIfAbsent(articleId, item.getItemName());
                }
            }
        }
        Map<Long, TontineStockGapQuery.ArticleQty> ordered = new HashMap<>();
        for (TontineStockGapQuery.ArticleQty row : stockGapQuery.linkedOrderQuantities(request.getId())) {
            ordered.put(row.articleId(), row);
            if (row.articleName() != null && !row.articleName().isBlank()) {
                names.putIfAbsent(row.articleId(), row.articleName());
            }
        }
        java.util.Set<Long> ids = new java.util.LinkedHashSet<>();
        ids.addAll(requested.keySet());
        ids.addAll(ordered.keySet());
        Map<Long, Integer> warehouse = new HashMap<>();
        for (TontineStockGapQuery.ArticleQty row : stockGapQuery.warehouse(ids)) {
            warehouse.put(row.articleId(), row.quantity());
        }
        List<TontineRequestCoverageDto> rows = new ArrayList<>();
        for (Long articleId : ids) {
            int onOrders = ordered.containsKey(articleId) ? ordered.get(articleId).quantity() : 0;
            int asked = requested.getOrDefault(articleId, 0);
            rows.add(new TontineRequestCoverageDto(articleId,
                    names.getOrDefault(articleId, "Article " + articleId),
                    asked, onOrders,
                    TontineStockGapCalculator.uncoveredAgainstRequest(onOrders, asked),
                    warehouse.getOrDefault(articleId, 0)));
        }
        rows.sort(java.util.Comparator.comparing(TontineRequestCoverageDto::articleName, String.CASE_INSENSITIVE_ORDER));
        return rows;
    }

    public List<LinkedTontineOrderDto> linkedOrders(Long id) {
        if (deliveryLinkRepository == null || id == null) {
            return List.of();
        }
        if (((StockTontineRequestRepository) getRepository()).findById(id).isEmpty()) {
            throw new ResourceNotFoundException("resource.not.found");
        }
        List<LinkedTontineOrderDto> orders = new ArrayList<>();
        for (StockTontineRequestDeliveryLink link : deliveryLinkRepository.findLinkedOrders(id)) {
            if (link.getDelivery() == null) {
                continue;
            }
            orders.add(toLinkedOrder(link.getDelivery()));
        }
        return orders;
    }

    private StockTontineRequest getByIdForDelivery(Long id) {
        return ((StockTontineRequestRepository) getRepository()).findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("resource.not.found"));
    }

    public List<StockTontineRequestItem> getItemsById(Long id) {
        StockTontineRequest request = getById(id);
        return request.getItems().stream()
                .sorted(ArticleSortOrder.forStockTontineRequestItems()
                        .thenComparing(item -> item.getSaleLine() != null && item.getSaleLine().getSalePackMode() != null
                                ? item.getSaleLine().getSalePackMode()
                                : com.optimize.elykia.core.enumaration.SalePackMode.UNIT)
                        .thenComparing(item -> item.getSaleLine() != null && item.getSaleLine().getPackCount() != null
                                ? item.getSaleLine().getPackCount()
                                : item.getQuantity() == null ? 0 : item.getQuantity()))
                .toList();
    }

    public Page<StockTontineRequestListDto> getAll(String collector, LocalDate startDate, LocalDate endDate, Pageable pageable) {
        StockTontineRequestRepository repo = (StockTontineRequestRepository) getRepository();
        String effectiveCollector = resolveCollector(collector);
        Page<StockTontineRequestListDto> page = repo.findFilteredList(
                effectiveCollector, startDate, endDate, resolveVisibleStatuses(), pageable);
        attachLinkedDeliveries(page.getContent());
        return page;
    }

    private void copyDeliveryLinks(StockTontineRequest origin, StockTontineRequest pending) {
        if (deliveryLinkRepository == null || origin.getId() == null || pending.getId() == null) {
            return;
        }
        for (StockTontineRequestDeliveryLink link : deliveryLinkRepository.findByStockRequestId(origin.getId())) {
            if (link.getDelivery() == null) {
                continue;
            }
            StockTontineRequestDeliveryLink copy = new StockTontineRequestDeliveryLink();
            copy.setStockTontineRequest(pending);
            copy.setDelivery(link.getDelivery());
            deliveryLinkRepository.save(copy);
        }
    }

    private void attachLinkedDeliveries(List<StockTontineRequestListDto> rows) {
        if (deliveryLinkRepository == null || rows == null || rows.isEmpty()) {
            return;
        }
        List<Long> ids = rows.stream().map(StockTontineRequestListDto::getId).toList();
        Map<Long, Integer> counts = new HashMap<>();
        for (Object[] row : deliveryLinkRepository.countByStockRequestIds(ids)) {
            counts.put((Long) row[0], ((Number) row[1]).intValue());
        }
        rows.forEach(dto -> dto.setLinkedOrderCount(counts.getOrDefault(dto.getId(), 0)));
    }

    private static LinkedTontineOrderDto toLinkedOrder(TontineDelivery delivery) {
        TontineMember member = delivery.getTontineMember();
        Client client = member == null ? null : member.getClient();
        String name = client == null ? "" : joinName(client.getFirstname(), client.getLastname());
        String reference = delivery.getReference() != null && !delivery.getReference().isBlank()
                ? delivery.getReference()
                : "LIV-" + delivery.getId();
        String status = delivery.getOrderStatus() == TontineDeliveryOrderStatus.CANCELLED
                ? TontineDeliveryOrderStatus.CANCELLED.name()
                : (member == null || member.getDeliveryStatus() == null ? "" : member.getDeliveryStatus().name());
        return new LinkedTontineOrderDto(
                delivery.getId(),
                member == null ? null : member.getId(),
                reference,
                name,
                status,
                delivery.getPlannedDeliveryDate());
    }

    private static String joinName(String firstname, String lastname) {
        String first = firstname == null ? "" : firstname.trim();
        String last = lastname == null ? "" : lastname.trim();
        return (first + " " + last).trim();
    }

    public com.optimize.elykia.core.dto.stock.StockRequestKpiDto getKpis(String collector, LocalDate startDate, LocalDate endDate) {
        StockTontineRequestRepository repo = (StockTontineRequestRepository) getRepository();
        String effectiveCollector = resolveCollector(collector);
        List<Object[]> counts = repo.countByStatusFiltered(effectiveCollector, startDate, endDate, resolveVisibleStatuses());

        long pending = 0;
        long validated = 0;
        long delivered = 0;
        long cancelledRefused = 0;

        for (Object[] row : counts) {
            StockRequestStatus status = (StockRequestStatus) row[0];
            long count = (Long) row[1];
            switch (status) {
                case CREATED -> pending = count;
                case VALIDATED -> validated = count;
                case DELIVERED -> delivered = count;
                case CANCELLED, REFUSED -> cancelledRefused += count;
                default -> { }
            }
        }

        return com.optimize.elykia.core.dto.stock.StockRequestKpiDto.builder()
                .total(pending + validated + delivered + cancelledRefused)
                .pending(pending)
                .validated(validated)
                .delivered(delivered)
                .build();
    }

    private String resolveCollector(String collector) {
        if (Objects.nonNull(collector)) {
            return collector;
        }
        User user = userService.getCurrentUser();
        if (user.is(UserProfilConstant.PROMOTER)) {
            return user.getUsername();
        }
        return null;
    }

    private List<StockRequestStatus> resolveVisibleStatuses() {
        User user = userService.getCurrentUser();
        if (user.is(UserProfilConstant.MAGASINIER)) {
            return List.of(StockRequestStatus.VALIDATED, StockRequestStatus.DELIVERED);
        }
        return List.of(
                StockRequestStatus.CREATED,
                StockRequestStatus.VALIDATED,
                StockRequestStatus.DELIVERED,
                StockRequestStatus.CANCELLED,
                StockRequestStatus.REFUSED);
    }

    /** @deprecated use {@link #getAll(String, LocalDate, LocalDate, Pageable)} */
    public Page<StockTontineRequestListDto> getAll(String collector, Pageable pageable) {
        return getAll(collector, null, null, pageable);
    }

    public byte[] generatePdfExport(LocalDate startDate, LocalDate endDate, String collector) {
        List<StockRequestStatus> statuses = List.of(StockRequestStatus.DELIVERED);

        // Security check: if promoter, force collector to be current user
        User user = userService.getCurrentUser();
        if (user.is(UserProfilConstant.PROMOTER)) {
            collector = user.getUsername();
        }

        List<StockRequestExportDTO> data = ((StockTontineRequestRepository) getRepository())
                .findAggregatedStockRequests(startDate, endDate, collector, statuses, null);

        long totalQuantity = data.stream().mapToLong(StockRequestExportDTO::getTotalQuantity).sum();

        StockExportPdfContextDto contextDto = StockExportPdfContextDto.builder()
                .title("Rapport des Sorties de Stock Tontine")
                .startDate(startDate != null ? startDate.toString() : "Début")
                .endDate(endDate != null ? endDate.toString() : "Fin")
                .collector(collector != null ? collector : "Tous")
                .generationDate(LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")))
                .items(data)
                .totalQuantity(totalQuantity)
                .build();

        Context context = new Context();
        UnitPriceVisibility.apply(context, OperationType.CASH);
        context.setVariable("context", contextDto);

        String html = templateEngine.process("stock-export", context);
        return pdfHtmlRenderer.htmlToPdf(html, PdfDocumentIdentity.footerLabel(contextDto.getTitle()));
    }
}
