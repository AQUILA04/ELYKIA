package com.optimize.elykia.inventory.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.elykia.inventory.domain.*;
import com.optimize.elykia.inventory.infrastructure.persistence.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Service de réapprovisionnement et gestion des bons de commande fournisseur (Lot 3, §6.1).
 */
@Service
@Transactional
@RequiredArgsConstructor
public class StockProcurementService {

    private static final List<PurchaseOrderStatus> OPEN_PO_STATUSES = List.of(
            PurchaseOrderStatus.SENT, PurchaseOrderStatus.PARTIALLY_RECEIVED);

    private final WarehouseStockPositionRepository positionRepository;
    private final ArticlesRepository articlesRepository;
    private final PurchaseOrderRepository purchaseOrderRepository;
    private final SupplierRepository supplierRepository;
    private final WarehouseStockService warehouseStockService;
    private final StockV2QueryService stockV2QueryService;

    public record ReplenishmentSuggestionDto(
            Long articleId,
            String articleCode,
            String articleName,
            int available,
            int inTransit,
            int pendingOrdered,
            int shortage,
            int reorderPoint,
            int maxLevel,
            int suggestedQuantity,
            double estimatedUnitCost,
            double estimatedTotal,
            String reason,
            String transferHint) {
    }

    @Transactional(readOnly = true)
    public Page<ReplenishmentSuggestionDto> getSuggestions(Long agencyId, String reasonFilter, Pageable pageable) {
        Long effectiveAgencyId = warehouseStockService.resolveAgencyId(agencyId);
        List<ReplenishmentSuggestionDto> all = computeSuggestions(effectiveAgencyId, reasonFilter);
        int start = (int) Math.min(pageable.getOffset(), all.size());
        int end = Math.min(start + pageable.getPageSize(), all.size());
        return new PageImpl<>(all.subList(start, end), pageable, all.size());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> summarizeSuggestions(Long agencyId) {
        Long effectiveAgencyId = warehouseStockService.resolveAgencyId(agencyId);
        List<ReplenishmentSuggestionDto> all = computeSuggestions(effectiveAgencyId, null);
        double totalEstimated = all.stream().mapToDouble(ReplenishmentSuggestionDto::estimatedTotal).sum();
        long outOfStock = all.stream().filter(s -> s.available() == 0).count();
        long withShortage = all.stream().filter(s -> s.shortage() > 0).count();
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("suggestionCount", all.size());
        summary.put("outOfStockCount", outOfStock);
        summary.put("withShortageCount", withShortage);
        summary.put("estimatedTotalValue", totalEstimated);
        return summary;
    }

    private List<ReplenishmentSuggestionDto> computeSuggestions(Long agencyId, String reasonFilter) {
        StockSettings settings = stockV2QueryService.getSettings(agencyId);
        int defaultLead = settings.getDefaultLeadTimeDays() != null ? settings.getDefaultLeadTimeDays() : 7;
        Map<Long, Integer> shortages = warehouseStockService.getShortagesByArticle(agencyId);
        List<WarehouseStockPosition> positions = positionRepository.findByAgencyId(agencyId);
        List<Long> articleIds = positions.stream().map(WarehouseStockPosition::getArticleId).distinct().toList();
        Map<Long, Articles> articlesById = articlesRepository.findAllById(articleIds).stream()
                .collect(Collectors.toMap(Articles::getId, Function.identity()));

        List<ReplenishmentSuggestionDto> result = new ArrayList<>();
        for (WarehouseStockPosition pos : positions) {
            Articles article = articlesById.get(pos.getArticleId());
            if (article == null) continue;
            int available = pos.availableQuantity();
            int inTransit = pos.getInTransitQuantity() != null ? pos.getInTransitQuantity() : 0;
            Integer pendingPo = purchaseOrderRepository.sumPendingOrderedByAgencyAndArticle(
                    agencyId, pos.getArticleId(), OPEN_PO_STATUSES);
            int ordered = pendingPo != null ? pendingPo : 0;
            int shortage = shortages.getOrDefault(pos.getArticleId(), 0);

            int lead = pos.getLeadTimeDays() != null ? pos.getLeadTimeDays() : defaultLead;
            int safety = pos.getSafetyStock() != null ? pos.getSafetyStock() : 0;
            int reorderPoint = pos.getMinQuantity() != null ? pos.getMinQuantity()
                    : (pos.getReorderPoint() != null ? pos.getReorderPoint()
                    : (int) Math.ceil((pos.getAvgDailyOut30d() != null ? pos.getAvgDailyOut30d() : 0.0) * lead + safety));
            int maxLevel = pos.getMaxQuantity() != null ? pos.getMaxQuantity()
                    : (pos.getOptimalStockLevel() != null ? pos.getOptimalStockLevel()
                    : Math.max(reorderPoint * 2, 10));

            if (available + ordered <= reorderPoint || shortage > 0) {
                int toOrder = Math.max(0, maxLevel - (available + inTransit + ordered) + shortage);
                if (toOrder <= 0 && shortage > 0) {
                    toOrder = shortage;
                }
                if (toOrder <= 0) continue;

                String reason = available == 0 ? "OUT_OF_STOCK"
                        : (shortage > 0 ? "BACKORDER" : "BELOW_REORDER_POINT");
                if (reasonFilter != null && !reasonFilter.isBlank() && !reasonFilter.equalsIgnoreCase(reason)) {
                    continue;
                }
                double unitCost = article.getPurchasePrice() > 0 ? article.getPurchasePrice() : 0.0;
                // Check if another agency has overstock
                String transferHint = positionRepository.findByArticleId(pos.getArticleId()).stream()
                        .filter(other -> !other.getAgencyId().equals(agencyId)
                                && other.getStockState() == StockState.OVERSTOCK
                                && other.availableQuantity() > 0)
                        .findFirst()
                        .map(other -> "Surstock disponible dans l'agence #" + other.getAgencyId()
                                + " (" + other.availableQuantity() + " u.)")
                        .orElse(null);

                result.add(new ReplenishmentSuggestionDto(
                        article.getId(),
                        article.getCode(),
                        article.getCommercialName(),
                        available,
                        inTransit,
                        ordered,
                        shortage,
                        reorderPoint,
                        maxLevel,
                        toOrder,
                        unitCost,
                        unitCost * toOrder,
                        reason,
                        transferHint));
            }
        }
        result.sort(Comparator.comparingInt(ReplenishmentSuggestionDto::available)
                .thenComparing(ReplenishmentSuggestionDto::articleName, Comparator.nullsLast(String::compareToIgnoreCase)));
        return result;
    }

    public PurchaseOrder createPurchaseOrder(
            Long agencyId, Long supplierId, LocalDate expectedDeliveryDate, String notes,
            List<Map<String, Object>> lines, String actor) {
        Long effectiveAgencyId = warehouseStockService.resolveAgencyId(agencyId);
        Supplier supplier = supplierRepository.findById(supplierId)
                .orElseThrow(() -> new ResourceNotFoundException("Fournisseur introuvable : " + supplierId));
        if (lines == null || lines.isEmpty()) {
            throw new CustomValidationException("Un bon de commande doit contenir au moins une ligne.");
        }
        if (lines.size() > 200) {
            throw new CustomValidationException("Un bon de commande ne peut pas dépasser 200 lignes.");
        }

        PurchaseOrder po = new PurchaseOrder();
        po.setReference("BC-" + LocalDate.now(ZoneOffset.UTC).getYear() + "-"
                + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        po.setAgencyId(effectiveAgencyId);
        po.setSupplier(supplier);
        po.setOrderDate(LocalDate.now(ZoneOffset.UTC));
        po.setExpectedDeliveryDate(expectedDeliveryDate != null
                ? expectedDeliveryDate
                : LocalDate.now(ZoneOffset.UTC).plusDays(supplier.getDefaultLeadTimeDays()));
        po.setNotes(notes);
        po.setCreatedBy(actor);

        for (Map<String, Object> lineMap : lines) {
            Long articleId = ((Number) lineMap.get("articleId")).longValue();
            int qty = ((Number) lineMap.get("quantityOrdered")).intValue();
            if (qty <= 0) {
                throw new CustomValidationException("La quantité commandée doit être strictement positive.");
            }
            Articles article = articlesRepository.findById(articleId)
                    .orElseThrow(() -> new ResourceNotFoundException("Article introuvable : " + articleId));
            double unitPrice = lineMap.get("unitPrice") != null
                    ? ((Number) lineMap.get("unitPrice")).doubleValue()
                    : article.getPurchasePrice();
            PurchaseOrderLine line = new PurchaseOrderLine();
            line.setArticleId(articleId);
            line.setQuantityOrdered(qty);
            line.setUnitPrice(unitPrice);
            line.setTotalPrice(unitPrice * qty);
            line.setNotes(lineMap.get("notes") != null ? lineMap.get("notes").toString() : null);
            po.addLine(line);
        }
        return purchaseOrderRepository.save(po);
    }

    @Transactional(readOnly = true)
    public Page<PurchaseOrder> searchPurchaseOrders(
            Long agencyId, PurchaseOrderStatus status, Long supplierId,
            LocalDate from, LocalDate to, String q, Pageable pageable) {
        Long effectiveAgencyId = warehouseStockService.resolveAgencyId(agencyId);
        return purchaseOrderRepository.search(effectiveAgencyId, status, supplierId, from, to, q, pageable);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getPurchaseOrderKpis(Long agencyId) {
        Long effectiveAgencyId = warehouseStockService.resolveAgencyId(agencyId);
        Double pendingValue = purchaseOrderRepository.sumPendingOrderedValue(effectiveAgencyId, OPEN_PO_STATUSES);
        long draftCount = purchaseOrderRepository.search(effectiveAgencyId, PurchaseOrderStatus.DRAFT, null, null, null, null, Pageable.ofSize(1)).getTotalElements();
        long sentCount = purchaseOrderRepository.search(effectiveAgencyId, PurchaseOrderStatus.SENT, null, null, null, null, Pageable.ofSize(1)).getTotalElements();
        long partialCount = purchaseOrderRepository.search(effectiveAgencyId, PurchaseOrderStatus.PARTIALLY_RECEIVED, null, null, null, null, Pageable.ofSize(1)).getTotalElements();
        Map<String, Object> kpis = new LinkedHashMap<>();
        kpis.put("pendingOrderedValue", pendingValue != null ? pendingValue : 0.0);
        kpis.put("draftCount", draftCount);
        kpis.put("sentCount", sentCount);
        kpis.put("partiallyReceivedCount", partialCount);
        return kpis;
    }

    public PurchaseOrder transitionPurchaseOrder(Long id, String action, String actor) {
        PurchaseOrder po = purchaseOrderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Bon de commande introuvable : " + id));
        switch (action.toLowerCase()) {
            case "submit" -> po.submit(actor);
            case "approve" -> po.approve(actor);
            case "send" -> po.send(actor);
            case "close" -> po.close(actor);
            case "cancel" -> po.cancel(actor);
            default -> throw new CustomValidationException("Action inconnue sur le bon de commande : " + action);
        }
        return purchaseOrderRepository.save(po);
    }
}
