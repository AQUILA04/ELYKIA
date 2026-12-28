package com.optimize.elykia.tontine.application;

import com.optimize.elykia.inventory.application.StockMovementService;
import com.optimize.elykia.inventory.application.StockValuationFacade;
import com.optimize.elykia.shared.pdf.UnitPriceVisibility;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.service.GenericService;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserPermission;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.inventory.web.dto.ArticleHistoryContext;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.tontine.domain.StockTontineRequest;
import com.optimize.elykia.tontine.domain.StockTontineRequestItem;
import com.optimize.elykia.inventory.domain.ArticleStockLotMovementType;
import com.optimize.elykia.inventory.domain.MovementType;
import com.optimize.elykia.shared.domain.OperationType;
import com.optimize.elykia.inventory.web.dto.FifoConsumptionResult;
import com.optimize.elykia.inventory.domain.StockHistoryReferenceType;
import com.optimize.elykia.sale.domain.StockRequestStatus;
import com.optimize.elykia.tontine.event.StockTontineRequestDeliveredEvent;
import com.optimize.elykia.tontine.event.TontineStockRequestValidatedEvent;
import com.optimize.elykia.tontine.infrastructure.persistence.StockTontineRequestDeliveryLinkRepository;
import com.optimize.elykia.tontine.domain.StockTontineRequestDeliveryLink;
import com.optimize.elykia.tontine.domain.TontineDelivery;
import com.optimize.elykia.tontine.infrastructure.persistence.StockTontineRequestRepository;
import com.optimize.elykia.inventory.application.ArticlesService;
import com.optimize.elykia.inventory.application.InventoryWarehouseGuard;
import com.optimize.elykia.finance.application.AccountingDayService;
import com.optimize.elykia.tontine.domain.TontineStockRequestSlices;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import com.optimize.elykia.shared.security.UserProfilConstant;
import com.optimize.elykia.tontine.domain.ArticleSortOrder;
import com.optimize.elykia.tontine.domain.StockRequestDeliveryPricing;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.elykia.tontine.web.dto.StockTontineRequestListDto;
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
import com.optimize.elykia.sale.web.dto.StockRequestExportDTO;
import com.optimize.elykia.sale.web.dto.PartialDeliveryResponseDTO;
import com.optimize.elykia.sale.web.dto.StockExportPdfContextDto;
import com.optimize.elykia.shared.pdf.PdfDocumentIdentity;
import com.optimize.elykia.shared.pdf.PdfHtmlRenderer;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

/**
 * @deprecated Remplacé par {@code com.optimize.elykia.commercialstock.application.CommercialStockRequestService}.
 */
@lombok.extern.slf4j.Slf4j
@Deprecated(since = "2.16.0", forRemoval = true)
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
    private com.optimize.elykia.tontine.application.TontineStockLayerService tontineStockLayerService;
    private com.optimize.elykia.commercialstock.api.CommercialStockRequestFacade commercialStockRequestFacade;
    /**
     * Quantité qu'une ancienne demande peut sortir : disponible de l'agence + ce que sa propre
     * réservation (portée par la demande unifiée) bloque déjà pour elle.
     */
    /**
     * Plafonne la quantité mobilisable par la préparation de la demande unifiée : une demande préparée
     * ne sort que ce qui a été prélevé. Sans préparation, la livraison sort tout ce qui est mobilisable.
     */
    static int capByPreparation(java.util.Map<Long, Integer> caps, Long articleId, int mobilizable, int requested) {
        Integer cap = caps.get(articleId);
        if (cap == null) {
            return mobilizable;
        }
        int allowed = Math.max(0, Math.min(mobilizable, cap));
        caps.put(articleId, Math.max(0, cap - Math.min(allowed, requested)));
        return allowed;
    }

    private java.util.Map<Long, Integer> preparedCaps(Long unifiedRequestId) {
        if (unifiedRequestId == null || commercialStockRequestFacade == null) {
            return new java.util.HashMap<>();
        }
        return new java.util.HashMap<>(commercialStockRequestFacade.preparedQuantities(unifiedRequestId));
    }

    private int mobilizableQuantity(Long agencyId, Long articleId, Long unifiedRequestId) {
        if (warehouseStockPort == null) {
            throw new IllegalStateException("Le moteur de stock magasin est indisponible.");
        }
        int reservedForThis = unifiedRequestId != null
                ? warehouseStockPort.getOpenReservedQuantity(
                        com.optimize.elykia.inventory.domain.WarehouseReservationType.COMMERCIAL_STOCK_REQUEST,
                        unifiedRequestId, articleId)
                : 0;
        return warehouseStockPort.getAvailableQuantity(agencyId, articleId) + reservedForThis;
    }

    private com.optimize.elykia.inventory.api.WarehouseStockPort warehouseStockPort;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setCommercialStockRequestFacade(
            com.optimize.elykia.commercialstock.api.CommercialStockRequestFacade commercialStockRequestFacade) {
        this.commercialStockRequestFacade = commercialStockRequestFacade;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setWarehouseStockPort(com.optimize.elykia.inventory.api.WarehouseStockPort warehouseStockPort) {
        this.warehouseStockPort = warehouseStockPort;
    }

    private void syncUnifiedRequest(StockTontineRequest request) {
        if (commercialStockRequestFacade == null || request == null || request.getId() == null) {
            return;
        }
        try {
            List<com.optimize.elykia.commercialstock.api.CommercialStockRequestFacade.RequestLineInput> lines =
                    request.getItems() == null ? List.of()
                            : request.getItems().stream()
                            .filter(i -> i.getArticle() != null && i.getArticle().getId() != null && i.getQuantity() != null && i.getQuantity() > 0)
                            .map(i -> new com.optimize.elykia.commercialstock.api.CommercialStockRequestFacade.RequestLineInput(
                                    i.getArticle().getId(),
                                    i.getQuantity(),
                                    i.getUnitPrice(),
                                    i.getPurchasePrice()))
                            .toList();
            com.optimize.elykia.commercialstock.api.CommercialStockRequestStatus unifiedStatus =
                    com.optimize.elykia.commercialstock.api.CommercialStockRequestStatus.valueOf(request.getStatus().name());
            commercialStockRequestFacade.syncLegacyRequestState(
                    request.getId(),
                    com.optimize.elykia.commercialstock.api.StockActivityType.TONTINE,
                    request.getReference(),
                    request.getAgencyId(),
                    request.getCommercialUsername(),
                    unifiedStatus,
                    request.getRequestDate(),
                    request.getValidationDate(),
                    request.getDeliveryDate(),
                    request.getNote(),
                    lines);
        } catch (RuntimeException e) {
            // Même transaction que l'opération : un échec de synchronisation annule tout (plus d'échec silencieux)
            log.error("Synchronisation de la demande {} vers la demande unifiée impossible", request.getId(), e);
            throw e;
        }
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setTontineStockLayerService(
            com.optimize.elykia.tontine.application.TontineStockLayerService tontineStockLayerService) {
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

    private java.time.Clock clock;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setClock(java.time.Clock clock) {
        this.clock = clock;
    }

    private void attachAgeDays(List<StockTontineRequestListDto> rows) {
        if (rows == null || rows.isEmpty() || clock == null) {
            return;
        }
        LocalDate today = LocalDate.now(clock.withZone(java.time.ZoneId.of("Africa/Lome")));
        for (StockTontineRequestListDto row : rows) {
            if (row.getRequestDate() == null) {
                continue;
            }
            row.setAgeDays((int) Math.max(0, java.time.temporal.ChronoUnit.DAYS.between(row.getRequestDate(), today)));
        }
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
        // Si c'est une création (ID null)
        if (request.getId() == null) {
            request.setStatus(StockRequestStatus.CREATED);
            request.setRequestDate(LocalDate.now());

            // Si le collector n'est pas défini, on prend l'utilisateur courant
            if (request.getCollector() == null) {
                request.setCollector(userService.getCurrentUser().getUsername());
            }

            // Génération de la référence
            Long maxId = ((StockTontineRequestRepository) getRepository()).findMaxId();
            long nextId = (maxId != null ? maxId : 0) + 1;

            LocalDate nowRef = LocalDate.now();
            String year = String.format("%04d", nowRef.getYear());
            String month = String.format("%02d", nowRef.getMonthValue());
            String hexId = String.format("%08X", nextId);

            String reference = "TRQ-" + year + "-" + month + "-" + hexId;
            request.setReference(reference);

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
        syncUnifiedRequest(saved != null ? saved : request);
        return saved;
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
        syncUnifiedRequest(result);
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

        // 1. Classification sur la position de l'agence (plus jamais sur les compteurs Articles).
        // Les colis partent entiers. Le stock mobilisable d'un article est partagé entre ses lignes
        // (gros, demi-gros, unité), les plus gros colis d'abord.
        Long unifiedRequestId = commercialStockRequestFacade != null
                ? commercialStockRequestFacade.findUnifiedRequestIdForLegacy(
                        request.getId(), com.optimize.elykia.commercialstock.api.StockActivityType.TONTINE)
                : null;
        java.util.Map<Long, Integer> caps = preparedCaps(unifiedRequestId);
        Map<Long, Integer> remainingByArticle = new HashMap<>();
        List<StockTontineRequestItem> orderedItems = new ArrayList<>(request.getItems());
        orderedItems.sort(TontineStockRequestSlices.deliveryOrder());
        for (StockTontineRequestItem item : orderedItems) {
            Articles article = articlesService.getById(item.getArticle().getId());
            int available = remainingByArticle.computeIfAbsent(article.getId(),
                    articleId -> capByPreparation(caps, articleId,
                            mobilizableQuantity(request.getAgencyId(), articleId, unifiedRequestId), Integer.MAX_VALUE));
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

        Map<Long, List<com.optimize.elykia.inventory.web.dto.FifoLotSlice>> slicesByArticle = new HashMap<>();

        // 2. Procéder aux mouvements de sortie magasin via le moteur unique
        for (StockTontineRequestItem item : deliverableItems) {
            Articles article = articlesService.getById(item.getArticle().getId());

            FifoConsumptionResult consumption;
            int reservedConsumed = unifiedRequestId != null
                    ? Math.min(item.getQuantity(), warehouseStockPort.getOpenReservedQuantity(
                            com.optimize.elykia.inventory.domain.WarehouseReservationType.COMMERCIAL_STOCK_REQUEST,
                            unifiedRequestId, article.getId()))
                    : 0;
            consumption = warehouseStockPort.releaseStockWithFifo(
                    request.getAgencyId(),
                    article.getId(),
                    item.getQuantity(),
                    reservedConsumed,
                    "SORTIE_TONTINE",
                    "STOCK_TONTINE_REQUEST",
                    request.getId(),
                    request.getReference(),
                    request.getCollector(),
                    "Livraison Tontine " + request.getReference(),
                    currentUser.getUsername());
            if (unifiedRequestId != null) {
                warehouseStockPort.fulfillReservations(
                        com.optimize.elykia.inventory.domain.WarehouseReservationType.COMMERCIAL_STOCK_REQUEST,
                        unifiedRequestId, article.getId(), reservedConsumed, currentUser.getUsername());
            }

            StockRequestDeliveryPricing.applyAtDelivery(
                    item,
                    article,
                    fifoEnabled,
                    consumption.getAverageUnitCost());
            if (consumption.getSlices() != null && !consumption.getSlices().isEmpty()) {
                slicesByArticle.merge(article.getId(), consumption.getSlices(), (current, incoming) -> {
                    List<com.optimize.elykia.inventory.web.dto.FifoLotSlice> merged = new ArrayList<>(current);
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
        syncUnifiedRequest(savedRequest != null ? savedRequest : request);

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

            Long maxId = ((StockTontineRequestRepository) getRepository()).findMaxId();
            long nextId = (maxId != null ? maxId : 0) + 1;
            LocalDate nowRef = LocalDate.now();
            String year = String.format("%04d", nowRef.getYear());
            String month = String.format("%02d", nowRef.getMonthValue());
            String hexId = String.format("%08X", nextId);
            pendingRequest.setReference("TRQ-" + year + "-" + month + "-" + hexId);

            double pendTotalSale = 0.0;
            double pendTotalPurchase = 0.0;
            
            for (StockTontineRequestItem pi : pendingRequestItems) {
                pendingRequest.addItem(pi);
                pendTotalSale += TontineStockRequestSlices.saleAmount(pi);
                pendTotalPurchase += pi.getQuantity() * (pi.getPurchasePrice() != null ? pi.getPurchasePrice() : 0.0);
            }
            pendingRequest.setTotalSalePrice(pendTotalSale);
            pendingRequest.setTotalPurchasePrice(pendTotalPurchase);

            StockTontineRequest savedPending = update(pendingRequest);
            copyDeliveryLinks(request, savedPending);
            syncUnifiedRequest(savedPending != null ? savedPending : pendingRequest);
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
        StockTontineRequest saved = update(request);
        syncUnifiedRequest(saved != null ? saved : request);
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
        StockTontineRequest saved = update(request);
        syncUnifiedRequest(saved != null ? saved : request);
    }

    @Override
    public StockTontineRequest getById(Long id) {
        return ((StockTontineRequestRepository) getRepository()).findByIdWithItems(id)
                .orElseThrow(() -> new ResourceNotFoundException("resource.not.found"));
    }

    public java.util.List<com.optimize.elykia.tontine.web.dto.LinkedTontineOrderDto> linkedOrders(Long requestId) {
        getById(requestId);
        if (deliveryLinkRepository == null) {
            return java.util.List.of();
        }
        java.util.List<com.optimize.elykia.tontine.web.dto.LinkedTontineOrderDto> orders = new java.util.ArrayList<>();
        for (StockTontineRequestDeliveryLink link : deliveryLinkRepository.findByStockRequestId(requestId)) {
            TontineDelivery delivery = link.getDelivery();
            if (delivery == null) {
                continue;
            }
            String clientName = delivery.getTontineMember() != null && delivery.getTontineMember().getClient() != null
                    ? delivery.getTontineMember().getClient().getFullName()
                    : null;
            String status = delivery.getTontineMember() != null && delivery.getTontineMember().getDeliveryStatus() != null
                    ? delivery.getTontineMember().getDeliveryStatus().name()
                    : (delivery.getOrderStatus() == null ? null : delivery.getOrderStatus().name());
            orders.add(new com.optimize.elykia.tontine.web.dto.LinkedTontineOrderDto(
                    delivery.getId(),
                    delivery.getReference(),
                    clientName,
                    status,
                    delivery.getPlannedDeliveryDate(),
                    delivery.getTotalAmount()));
        }
        orders.sort(java.util.Comparator.comparing(
                order -> order.reference() == null ? "" : order.reference()));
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
                                : com.optimize.elykia.inventory.domain.SalePackMode.UNIT)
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
        attachAgeDays(page.getContent());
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
        Map<Long, List<String>> refs = new java.util.HashMap<>();
        for (StockTontineRequestDeliveryLink link : deliveryLinkRepository.findByStockRequestIds(ids)) {
            if (link.getDelivery() == null || link.getStockTontineRequest() == null) {
                continue;
            }
            TontineDelivery delivery = link.getDelivery();
            String label = delivery.getReference() != null && !delivery.getReference().isBlank()
                    ? delivery.getReference()
                    : "LIV-" + delivery.getId();
            refs.computeIfAbsent(link.getStockTontineRequest().getId(), id -> new ArrayList<>()).add(label);
        }
        refs.values().forEach(list -> list.sort(String::compareTo));
        rows.forEach(dto -> dto.setLinkedOrderReferences(refs.getOrDefault(dto.getId(), List.of())));
    }

    public com.optimize.elykia.sale.web.dto.StockRequestKpiDto getKpis(String collector, LocalDate startDate, LocalDate endDate) {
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

        return com.optimize.elykia.sale.web.dto.StockRequestKpiDto.builder()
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
