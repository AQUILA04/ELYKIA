package com.optimize.elykia.inventory.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.inventory.domain.ArticleSalePack;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.domain.PurchaseOrder;
import com.optimize.elykia.inventory.domain.PurchaseOrderLine;
import com.optimize.elykia.inventory.domain.PurchaseOrderStatus;
import com.optimize.elykia.inventory.domain.ReceptionSalePack;
import com.optimize.elykia.inventory.domain.ReceptionStatus;
import com.optimize.elykia.inventory.domain.StockEntryPackagingMode;
import com.optimize.elykia.inventory.domain.StockReception;
import com.optimize.elykia.inventory.domain.StockReceptionItem;
import com.optimize.elykia.inventory.domain.StockSettings;
import com.optimize.elykia.inventory.domain.Supplier;
import com.optimize.elykia.inventory.domain.WarehouseReservationStatus;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.PurchaseOrderRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockReceptionItemRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockReceptionRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.SupplierRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.WarehouseStockReservationRepository;
import com.optimize.elykia.inventory.web.dto.StockReceptionValidateRequest;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Réception fournisseur v2 (écran 05) : saisie de ce qui est livré, refusé et accepté, soumission,
 * validation par un responsable. Seule la quantité acceptée entre en stock ; la validation, l'entrée
 * FIFO, le journal, la réallocation aux reliquats et la dépense passent par {@link StockReceptionService},
 * déjà utilisé par l'ancien circuit, qui reste disponible pour une réception sans bon de commande.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StockReceptionV2Service {

    /** Étapes de la liste : saisie, à valider, puis les statuts terminaux. */
    public static final List<String> STAGES = List.of("DRAFT", "TO_VALIDATE", "VALIDATED", "REFUSED", "CANCELLED");

    private static final Set<PurchaseOrderStatus> RECEIVABLE_PO = Set.of(
            PurchaseOrderStatus.APPROVED, PurchaseOrderStatus.SENT, PurchaseOrderStatus.PARTIALLY_RECEIVED);
    private static final List<WarehouseReservationStatus> SHORTAGE = List.of(
            WarehouseReservationStatus.PARTIALLY_RESERVED, WarehouseReservationStatus.BACKORDERED);

    private final StockReceptionRepository receptionRepository;
    private final StockReceptionItemRepository itemRepository;
    private final StockReceptionService receptionService;
    private final PurchaseOrderRepository purchaseOrderRepository;
    private final SupplierRepository supplierRepository;
    private final ArticlesRepository articlesRepository;
    private final WarehouseStockReservationRepository reservationRepository;
    private final WarehouseStockService warehouseStockService;
    private final StockV2QueryService queryService;
    private final UserService userService;

    // ------------------------------------------------------------------ Contrats

    public record ReceptionSummary(
            Long id, String reference, String stage, ReceptionStatus status, LocalDate receptionDate, Long agencyId,
            Long supplierId, String supplierName, Long purchaseOrderId, String purchaseOrderReference,
            String deliveryNoteNumber, String invoiceNumber, long lineCount, long quantityReceived, long quantityRejected,
            Double totalAmount, String receivedBy, LocalDateTime submittedAt, String validatedBy, LocalDateTime validatedAt,
            String refusalReason) {
    }

    public record ReceptionLine(
            Long itemId, Long articleId, String articleCode, String articleName, Long purchaseOrderLineId,
            Integer quantityOrdered, int quantityReceived, int quantityRejected, int quantityAccepted, String rejectionReason,
            Double unitPrice, Double lastPurchasePrice, Double priceGapPercent, boolean priceOutOfTolerance,
            String priceComment, Integer orderGap) {
    }

    public record ReceptionDetail(
            ReceptionSummary header, List<ReceptionLine> lines, List<String> warnings, List<String> blockers,
            double priceTolerancePercent, boolean pricesVisible) {
    }

    public record PreviewLine(Long articleId, String articleName, int quantityAccepted, Double unitPrice, Double value,
                              int backorderServed) {
    }

    public record ValidationPreview(List<PreviewLine> lots, int acceptedUnits, int rejectedUnits, Double expenseAmount,
                                    int backorderUnitsServed, List<String> warnings, List<String> blockers) {
    }

    public record LineInput(Long itemId, Long articleId, Integer quantityReceived, Integer quantityRejected,
                            String rejectionReason, Double unitPrice, String priceComment) {
    }

    public record CreateRequest(Long agencyId, Long purchaseOrderId, Long supplierId, String deliveryNoteNumber,
                                String invoiceNumber, LocalDate receptionDate, List<LineInput> lines) {
    }

    public record UpdateRequest(String deliveryNoteNumber, String invoiceNumber, List<LineInput> lines) {
    }

    // ------------------------------------------------------------------ Lecture

    public Page<ReceptionSummary> search(Long agencyId, String stage, Long supplierId, Long purchaseOrderId, String q,
                                         Pageable pageable) {
        Long effectiveAgencyId = AgencyContext.getCurrentAgencyId() != null ? AgencyContext.getCurrentAgencyId() : agencyId;
        ReceptionStatus status = null;
        Boolean submitted = null;
        String s = stage == null || stage.isBlank() ? "ALL" : stage.trim().toUpperCase(Locale.ROOT);
        switch (s) {
            case "ALL" -> { }
            case "DRAFT" -> { status = ReceptionStatus.PENDING; submitted = false; }
            case "TO_VALIDATE" -> { status = ReceptionStatus.PENDING; submitted = true; }
            case "VALIDATED" -> status = ReceptionStatus.VALIDATED;
            case "REFUSED" -> status = ReceptionStatus.REFUSED;
            case "CANCELLED" -> status = ReceptionStatus.CANCELLED;
            default -> throw new CustomValidationException("Étape de réception inconnue : " + stage);
        }
        Page<StockReception> page = receptionRepository.searchV2(
                effectiveAgencyId, status, submitted, supplierId, purchaseOrderId, q, pageable);
        List<Long> ids = page.getContent().stream().map(StockReception::getId).toList();
        Map<Long, Object[]> totals = new HashMap<>();
        if (!ids.isEmpty()) {
            itemRepository.totalsByReceptionIds(ids).forEach(row -> totals.put(((Number) row[0]).longValue(), row));
        }
        Map<Long, String> suppliers = supplierNames(page.getContent().stream().map(StockReception::getSupplierId).toList());
        Map<Long, String> orders = orderReferences(page.getContent().stream().map(StockReception::getPurchaseOrderId).toList());
        boolean prices = canSeePrices();
        return page.map(r -> {
            Object[] t = totals.get(r.getId());
            return summary(r, suppliers, orders,
                    t != null ? ((Number) t[1]).longValue() : 0,
                    t != null ? ((Number) t[2]).longValue() : 0,
                    t != null ? ((Number) t[3]).longValue() : 0, prices);
        });
    }

    /** Compteurs des onglets de la liste. */
    public Map<String, Long> counters(Long agencyId) {
        Long effectiveAgencyId = AgencyContext.getCurrentAgencyId() != null ? AgencyContext.getCurrentAgencyId() : agencyId;
        Map<String, Long> out = new LinkedHashMap<>();
        STAGES.forEach(st -> out.put(st, 0L));
        for (Object[] row : receptionRepository.countByStatus(effectiveAgencyId)) {
            ReceptionStatus status = (ReceptionStatus) row[0];
            long count = ((Number) row[1]).longValue();
            long submitted = row[2] != null ? ((Number) row[2]).longValue() : 0;
            switch (status) {
                case PENDING -> {
                    out.put("DRAFT", count - submitted);
                    out.put("TO_VALIDATE", submitted);
                }
                case VALIDATED -> out.put("VALIDATED", count);
                case REFUSED -> out.put("REFUSED", count);
                case CANCELLED -> out.put("CANCELLED", count);
            }
        }
        return out;
    }

    public ReceptionDetail get(Long id) {
        StockReception r = load(id);
        return detail(r);
    }

    /** Ce que la validation fera : lots créés, reliquats servis, dépense ; et ce qui la bloque. */
    public ValidationPreview validationPreview(Long id) {
        StockReception r = load(id);
        StockSettings settings = queryService.getSettings(r.getAgencyId());
        Map<Long, Articles> articles = articles(r);
        boolean prices = canSeePrices();
        List<PreviewLine> lots = new ArrayList<>();
        int accepted = 0;
        int rejected = 0;
        int served = 0;
        double expense = 0;
        Map<Long, Integer> remainingShortage = new HashMap<>();
        for (StockReceptionItem item : sortedItems(r)) {
            int acc = accepted(item);
            rejected += nz(item.getQuantityRejected());
            if (acc <= 0) {
                continue;
            }
            Long articleId = item.getArticle().getId();
            int shortage = remainingShortage.computeIfAbsent(articleId, a -> r.getAgencyId() == null ? 0
                    : nz(reservationRepository.sumShortageByAgencyAndArticle(r.getAgencyId(), a, SHORTAGE)));
            int serve = Math.min(shortage, acc);
            remainingShortage.put(articleId, shortage - serve);
            served += serve;
            accepted += acc;
            double value = acc * (item.getUnitPrice() != null ? item.getUnitPrice() : 0.0);
            expense += value;
            Articles a = articles.get(articleId);
            lots.add(new PreviewLine(articleId, a != null ? a.getCommercialName() : "Article #" + articleId, acc,
                    prices ? item.getUnitPrice() : null, prices ? value : null, serve));
        }
        return new ValidationPreview(lots, accepted, rejected, prices ? expense : null, served,
                warnings(r), blockers(r, settings, articles));
    }

    // ------------------------------------------------------------------ Saisie

    @Transactional
    public ReceptionDetail create(CreateRequest request) {
        if (request == null) {
            throw new CustomValidationException("Requête de réception vide.");
        }
        String actor = currentUsername();
        StockReception r = new StockReception();
        r.setStatus(ReceptionStatus.PENDING);
        r.setReference("RCP-" + System.currentTimeMillis());
        r.setReceptionDate(request.receptionDate() != null ? request.receptionDate() : LocalDate.now());
        r.setReceivedBy(actor);
        r.setDeliveryNoteNumber(trim(request.deliveryNoteNumber()));
        r.setInvoiceNumber(trim(request.invoiceNumber()));

        if (request.purchaseOrderId() != null) {
            PurchaseOrder po = purchaseOrderRepository.findByIdWithLines(request.purchaseOrderId())
                    .orElseThrow(() -> new ResourceNotFoundException("Bon de commande introuvable : " + request.purchaseOrderId()));
            assertAgency(po.getAgencyId());
            if (!RECEIVABLE_PO.contains(po.getStatus())) {
                throw new CustomValidationException("Le bon de commande " + po.getReference()
                        + " n'est pas en attente de livraison.");
            }
            receptionRepository.searchV2(null, ReceptionStatus.PENDING, null, null, po.getId(), null, Pageable.ofSize(1))
                    .stream().findFirst().ifPresent(existing -> {
                        throw new CustomValidationException("Une réception est déjà en cours pour ce bon de commande : "
                                + existing.getReference() + ".");
                    });
            r.setAgencyId(po.getAgencyId());
            r.setSupplierId(po.getSupplier() != null ? po.getSupplier().getId() : null);
            r.setPurchaseOrderId(po.getId());
            Map<Long, Articles> articles = articlesById(po.getLines().stream().map(PurchaseOrderLine::getArticleId).toList());
            for (PurchaseOrderLine line : po.getLines()) {
                int remaining = line.remainingToReceive();
                if (remaining <= 0) {
                    continue;
                }
                Articles article = articles.get(line.getArticleId());
                if (article == null) {
                    continue;
                }
                StockReceptionItem item = newItem(article, line.getUnitPrice());
                item.setPurchaseOrderLineId(line.getId());
                item.setQuantityOrdered(remaining);
                applyQuantities(item, remaining, 0, null);
                r.addItem(item);
            }
            if (r.getItems().isEmpty()) {
                throw new CustomValidationException("Tout le bon de commande " + po.getReference() + " a déjà été reçu.");
            }
        } else {
            if (request.supplierId() == null) {
                throw new CustomValidationException("Indiquez le fournisseur ou le bon de commande.");
            }
            supplierRepository.findById(request.supplierId())
                    .orElseThrow(() -> new ResourceNotFoundException("Fournisseur introuvable : " + request.supplierId()));
            r.setSupplierId(request.supplierId());
            r.setAgencyId(warehouseStockService.resolveAgencyId(request.agencyId()));
            if (request.lines() == null || request.lines().isEmpty()) {
                throw new CustomValidationException("Ajoutez au moins un article reçu.");
            }
            for (LineInput in : request.lines()) {
                r.addItem(newFreeItem(in));
            }
        }
        recomputeTotal(r);
        return detail(receptionRepository.save(r));
    }

    @Transactional
    public ReceptionDetail update(Long id, UpdateRequest request) {
        StockReception r = load(id);
        assertEditable(r);
        if (request == null) {
            return detail(r);
        }
        if (request.deliveryNoteNumber() != null) {
            r.setDeliveryNoteNumber(trim(request.deliveryNoteNumber()));
        }
        if (request.invoiceNumber() != null) {
            r.setInvoiceNumber(trim(request.invoiceNumber()));
        }
        if (request.lines() != null) {
            Map<Long, StockReceptionItem> byId = r.getItems().stream()
                    .collect(Collectors.toMap(StockReceptionItem::getId, Function.identity()));
            for (LineInput in : request.lines()) {
                if (in.itemId() == null) {
                    if (r.getPurchaseOrderId() != null) {
                        throw new CustomValidationException(
                                "Une réception sur bon de commande ne reçoit que les articles commandés.");
                    }
                    r.addItem(newFreeItem(in));
                    continue;
                }
                StockReceptionItem item = byId.get(in.itemId());
                if (item == null) {
                    throw new ResourceNotFoundException("Ligne de réception introuvable : " + in.itemId());
                }
                int received = in.quantityReceived() != null ? in.quantityReceived() : nz(item.getQuantityReceived());
                int refused = in.quantityRejected() != null ? in.quantityRejected() : nz(item.getQuantityRejected());
                applyQuantities(item, received, refused,
                        in.rejectionReason() != null ? in.rejectionReason() : item.getRejectionReason());
                if (in.unitPrice() != null) {
                    if (in.unitPrice() < 0) {
                        throw new CustomValidationException("Le prix unitaire ne peut pas être négatif.");
                    }
                    item.setUnitPrice(in.unitPrice());
                }
                if (in.priceComment() != null) {
                    item.setPriceComment(trim(in.priceComment()));
                }
                item.setTotalPrice(accepted(item) * (item.getUnitPrice() != null ? item.getUnitPrice() : 0.0));
            }
        }
        recomputeTotal(r);
        return detail(receptionRepository.save(r));
    }

    /** Le magasinier soumet sa saisie : elle doit être complète et cohérente. */
    @Transactional
    public ReceptionDetail submit(Long id) {
        StockReception r = load(id);
        assertEditable(r);
        List<String> blockers = blockers(r, queryService.getSettings(r.getAgencyId()), articles(r));
        if (!blockers.isEmpty()) {
            throw new CustomValidationException(String.join(" ", blockers));
        }
        r.setSubmittedAt(LocalDateTime.now());
        r.setSubmittedBy(currentUsername());
        return detail(receptionRepository.save(r));
    }

    // ------------------------------------------------------------------ Décision

    /**
     * Validation par un responsable (jamais l'auteur de la saisie) : seule la quantité acceptée entre en stock,
     * puis le bon de commande est mis à jour (reçu, reçu partiellement).
     */
    @Transactional
    public ReceptionDetail validate(Long id) {
        StockReception r = load(id);
        if (r.getStatus() != ReceptionStatus.PENDING) {
            throw new CustomValidationException("Seules les réceptions en attente peuvent être validées.");
        }
        if (r.getSubmittedAt() == null) {
            throw new CustomValidationException("La réception doit d'abord être soumise par le magasinier.");
        }
        List<String> blockers = blockers(r, queryService.getSettings(r.getAgencyId()), articles(r));
        if (!blockers.isEmpty()) {
            throw new CustomValidationException(String.join(" ", blockers));
        }
        StockReceptionValidateRequest request = new StockReceptionValidateRequest();
        for (StockReceptionItem item : r.getItems()) {
            item.setQuantityAccepted(accepted(item));
            item.setQuantity(accepted(item));
            if (accepted(item) > 0) {
                StockReceptionValidateRequest.Line line = new StockReceptionValidateRequest.Line();
                line.setItemId(item.getId());
                line.setUnitPrice(item.getUnitPrice());
                line.setUnitSalePrice(item.getUnitSalePrice());
                line.setWholesaleSalePrice(item.getWholesaleSalePrice());
                line.setHalfWholesaleSalePrice(item.getHalfWholesaleSalePrice());
                request.getItems().add(line);
            }
        }
        receptionService.validateReception(id, request);
        applyToPurchaseOrder(r, +1);
        return detail(r);
    }

    @Transactional
    public ReceptionDetail refuse(Long id, String reason) {
        StockReception r = load(id);
        if (reason == null || reason.isBlank()) {
            throw new CustomValidationException("Le motif du refus est obligatoire.");
        }
        receptionService.refuseReception(id, reason.trim());
        return detail(r);
    }

    /** Annulation : en attente par l'auteur ou un responsable ; validée par un administrateur si le disponible suffit. */
    @Transactional
    public ReceptionDetail cancel(Long id) {
        StockReception r = load(id);
        boolean wasValidated = r.getStatus() == ReceptionStatus.VALIDATED;
        receptionService.cancelReception(id);
        if (wasValidated) {
            applyToPurchaseOrder(r, -1);
        }
        return detail(r);
    }

    // ------------------------------------------------------------------ Règles

    private List<String> blockers(StockReception r, StockSettings settings, Map<Long, Articles> articles) {
        List<String> out = new ArrayList<>();
        if (r.getItems().isEmpty() || r.getItems().stream().noneMatch(i -> nz(i.getQuantityReceived()) > 0)) {
            out.add("Aucune quantité reçue n'est saisie.");
        }
        double tolerance = tolerance(settings);
        for (StockReceptionItem item : sortedItems(r)) {
            String name = articleName(item, articles);
            int received = nz(item.getQuantityReceived());
            int refused = nz(item.getQuantityRejected());
            if (refused > received) {
                out.add("« " + name + " » : le refusé dépasse le reçu.");
            }
            if (refused > 0 && blank(item.getRejectionReason())) {
                out.add("« " + name + " » : indiquez le motif du refus.");
            }
            if (received - refused > 0 && (item.getUnitPrice() == null || item.getUnitPrice() <= 0)) {
                out.add("« " + name + " » : le prix facturé est obligatoire.");
            }
            Double gap = priceGap(item, articles.get(item.getArticle().getId()));
            if (gap != null && Math.abs(gap) > tolerance && blank(item.getPriceComment())) {
                out.add("« " + name + " » : prix hors tolérance (" + Math.round(gap) + " %), commentaire obligatoire.");
            }
        }
        return out;
    }

    private List<String> warnings(StockReception r) {
        List<String> out = new ArrayList<>();
        Map<Long, Articles> articles = articles(r);
        for (StockReceptionItem item : sortedItems(r)) {
            if (item.getQuantityOrdered() == null) {
                continue;
            }
            int gap = nz(item.getQuantityReceived()) - item.getQuantityOrdered();
            if (gap < 0) {
                out.add("« " + articleName(item, articles) + " » : " + (-gap) + " de moins que le reliquat commandé (reste à livrer).");
            } else if (gap > 0) {
                out.add("« " + articleName(item, articles) + " » : " + gap + " de plus que le reliquat commandé.");
            }
        }
        return out;
    }

    private void applyToPurchaseOrder(StockReception r, int sign) {
        if (r.getPurchaseOrderId() == null) {
            return;
        }
        PurchaseOrder po = purchaseOrderRepository.findByIdForUpdate(r.getPurchaseOrderId()).orElse(null);
        if (po == null) {
            return;
        }
        Map<Long, PurchaseOrderLine> lines = po.getLines().stream()
                .collect(Collectors.toMap(PurchaseOrderLine::getId, Function.identity()));
        for (StockReceptionItem item : r.getItems()) {
            PurchaseOrderLine line = item.getPurchaseOrderLineId() != null ? lines.get(item.getPurchaseOrderLineId()) : null;
            if (line == null) {
                continue;
            }
            int qty = nz(item.getQuantityAccepted() != null ? item.getQuantityAccepted() : item.getQuantity());
            line.setQuantityReceived(Math.max(0, nz(line.getQuantityReceived()) + sign * qty));
        }
        po.refreshReceptionStatus();
        purchaseOrderRepository.save(po);
    }

    // ------------------------------------------------------------------ Outils

    private StockReception load(Long id) {
        StockReception r = receptionRepository.findByIdWithItems(id)
                .orElseThrow(() -> new ResourceNotFoundException("Réception introuvable : " + id));
        assertAgency(r.getAgencyId());
        return r;
    }

    private static void assertAgency(Long agencyId) {
        Long ctx = AgencyContext.getCurrentAgencyId();
        if (ctx != null && agencyId != null && !ctx.equals(agencyId)) {
            throw new ResourceNotFoundException("Réception introuvable pour votre agence.");
        }
    }

    private static void assertEditable(StockReception r) {
        if (r.getStatus() != ReceptionStatus.PENDING) {
            throw new CustomValidationException("Seule une réception en attente peut être modifiée.");
        }
        if (r.getSubmittedAt() != null) {
            throw new CustomValidationException("Réception déjà soumise : elle attend la décision du responsable.");
        }
    }

    private StockReceptionItem newFreeItem(LineInput in) {
        if (in.articleId() == null) {
            throw new CustomValidationException("Chaque ligne doit indiquer un article.");
        }
        Articles article = articlesRepository.findById(in.articleId())
                .orElseThrow(() -> new ResourceNotFoundException("Article introuvable : " + in.articleId()));
        StockReceptionItem item = newItem(article, in.unitPrice() != null ? in.unitPrice() : article.getPurchasePrice());
        applyQuantities(item, in.quantityReceived() != null ? in.quantityReceived() : 0,
                in.quantityRejected() != null ? in.quantityRejected() : 0, in.rejectionReason());
        item.setPriceComment(trim(in.priceComment()));
        item.setTotalPrice(accepted(item) * (item.getUnitPrice() != null ? item.getUnitPrice() : 0.0));
        return item;
    }

    private static StockReceptionItem newItem(Articles article, Double unitPrice) {
        StockReceptionItem item = new StockReceptionItem();
        item.setArticle(article);
        item.setUnitPrice(unitPrice);
        item.setEntryPackagingMode(StockEntryPackagingMode.UNIT);
        item.setUnitSalePrice(article.getSellingPrice());
        item.setWholesaleSalePrice(article.getWholesaleSalePrice());
        item.setHalfWholesaleSalePrice(article.getHalfWholesaleSalePrice());
        if (article.getSalePacks() != null) {
            for (ArticleSalePack pack : article.getSalePacks()) {
                if (pack.getQuantity() != null && pack.getSalePrice() != null) {
                    item.getSalePacks().add(new ReceptionSalePack(pack.getQuantity(), pack.getSalePrice()));
                }
            }
        }
        return item;
    }

    static void applyQuantities(StockReceptionItem item, int received, int refused, String reason) {
        if (received < 0 || refused < 0) {
            throw new CustomValidationException("Les quantités ne peuvent pas être négatives.");
        }
        item.setQuantityReceived(received);
        item.setQuantityRejected(refused);
        item.setRejectionReason(refused > 0 ? trim(reason) : null);
        int acc = Math.max(0, received - refused);
        item.setQuantityAccepted(acc);
        item.setQuantity(acc);
        item.setTotalPrice(acc * (item.getUnitPrice() != null ? item.getUnitPrice() : 0.0));
    }

    private static void recomputeTotal(StockReception r) {
        r.setTotalAmount(r.getItems().stream()
                .mapToDouble(i -> i.getTotalPrice() != null ? i.getTotalPrice() : 0.0).sum());
    }

    static int accepted(StockReceptionItem item) {
        if (item.getQuantityReceived() == null) {
            return nz(item.getQuantity());
        }
        return Math.max(0, nz(item.getQuantityReceived()) - nz(item.getQuantityRejected()));
    }

    /** Écart du prix facturé par rapport au dernier prix d'achat connu, en %. */
    static Double priceGap(StockReceptionItem item, Articles article) {
        if (article == null || item.getUnitPrice() == null || article.getPurchasePrice() <= 0) {
            return null;
        }
        return (item.getUnitPrice() - article.getPurchasePrice()) / article.getPurchasePrice() * 100.0;
    }

    private static double tolerance(StockSettings settings) {
        return settings != null && settings.getPriceTolerancePercent() != null ? settings.getPriceTolerancePercent() : 20.0;
    }

    private ReceptionDetail detail(StockReception r) {
        StockSettings settings = queryService.getSettings(r.getAgencyId());
        Map<Long, Articles> articles = articles(r);
        boolean prices = canSeePrices();
        double tolerance = tolerance(settings);
        List<ReceptionLine> lines = new ArrayList<>();
        long received = 0;
        long refused = 0;
        for (StockReceptionItem item : sortedItems(r)) {
            Articles a = articles.get(item.getArticle().getId());
            Double gap = priceGap(item, a);
            int rec = item.getQuantityReceived() != null ? item.getQuantityReceived() : nz(item.getQuantity());
            received += rec;
            refused += nz(item.getQuantityRejected());
            lines.add(new ReceptionLine(item.getId(), item.getArticle().getId(), a != null ? a.getCode() : null,
                    articleName(item, articles), item.getPurchaseOrderLineId(), item.getQuantityOrdered(), rec,
                    nz(item.getQuantityRejected()), accepted(item), item.getRejectionReason(),
                    prices ? item.getUnitPrice() : null, prices && a != null ? a.getPurchasePrice() : null,
                    prices && gap != null ? Math.round(gap * 10) / 10.0 : null,
                    gap != null && Math.abs(gap) > tolerance, item.getPriceComment(),
                    item.getQuantityOrdered() != null ? rec - item.getQuantityOrdered() : null));
        }
        ReceptionSummary header = summary(r, supplierNames(List.of(nzId(r.getSupplierId()))),
                orderReferences(List.of(nzId(r.getPurchaseOrderId()))), r.getItems().size(), received, refused, prices);
        List<String> blockers = r.getStatus() == ReceptionStatus.PENDING ? blockers(r, settings, articles) : List.of();
        return new ReceptionDetail(header, lines, warnings(r), blockers, tolerance, prices);
    }

    private static ReceptionSummary summary(StockReception r, Map<Long, String> suppliers, Map<Long, String> orders,
                                            long lineCount, long received, long refused, boolean prices) {
        return new ReceptionSummary(r.getId(), r.getReference(), stage(r), r.getStatus(), r.getReceptionDate(),
                r.getAgencyId(), r.getSupplierId(), suppliers.get(r.getSupplierId()), r.getPurchaseOrderId(),
                orders.get(r.getPurchaseOrderId()), r.getDeliveryNoteNumber(), r.getInvoiceNumber(), lineCount, received,
                refused, prices ? r.getTotalAmount() : null, r.getReceivedBy(), r.getSubmittedAt(), r.getValidatedBy(),
                r.getValidatedAt(), r.getRefusalReason());
    }

    static String stage(StockReception r) {
        return switch (r.getStatus()) {
            case PENDING -> r.getSubmittedAt() != null ? "TO_VALIDATE" : "DRAFT";
            case VALIDATED -> "VALIDATED";
            case REFUSED -> "REFUSED";
            case CANCELLED -> "CANCELLED";
        };
    }

    private static List<StockReceptionItem> sortedItems(StockReception r) {
        return r.getItems().stream()
                .sorted(Comparator.comparing(StockReceptionItem::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    private Map<Long, Articles> articles(StockReception r) {
        return articlesById(r.getItems().stream().map(i -> i.getArticle().getId()).toList());
    }

    private Map<Long, Articles> articlesById(List<Long> ids) {
        Set<Long> distinct = new HashSet<>(ids);
        distinct.remove(null);
        return articlesRepository.findAllById(distinct).stream().collect(Collectors.toMap(Articles::getId, Function.identity()));
    }

    private static String articleName(StockReceptionItem item, Map<Long, Articles> articles) {
        Articles a = articles.get(item.getArticle().getId());
        return a != null ? a.getCommercialName() : "Article #" + item.getArticle().getId();
    }

    private Map<Long, String> supplierNames(List<Long> ids) {
        Set<Long> distinct = new HashSet<>(ids);
        distinct.remove(null);
        distinct.remove(-1L);
        if (distinct.isEmpty()) {
            return new HashMap<>();
        }
        return supplierRepository.findAllById(distinct).stream().collect(Collectors.toMap(Supplier::getId, Supplier::getName));
    }

    private Map<Long, String> orderReferences(List<Long> ids) {
        Set<Long> distinct = new HashSet<>(ids);
        distinct.remove(null);
        distinct.remove(-1L);
        if (distinct.isEmpty()) {
            return new HashMap<>();
        }
        return purchaseOrderRepository.findAllById(distinct).stream()
                .collect(Collectors.toMap(PurchaseOrder::getId, PurchaseOrder::getReference));
    }

    private static Long nzId(Long id) {
        return Objects.requireNonNullElse(id, -1L);
    }

    private boolean canSeePrices() {
        User user = userService.getCurrentUser();
        return user != null && user.getPermissions() != null && user.getPermissions().stream()
                .anyMatch(p -> UserPermissionConstant.SHOW_PURCHASE_PRICE.equals(p.getName()) || "ROLE_ADMIN".equals(p.getName()));
    }

    private String currentUsername() {
        User user = userService.getCurrentUser();
        return user != null ? user.getUsername() : "system";
    }

    private static int nz(Integer v) {
        return v != null ? v : 0;
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    private static String trim(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
