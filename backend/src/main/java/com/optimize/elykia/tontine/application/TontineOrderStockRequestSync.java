package com.optimize.elykia.tontine.application;

import com.optimize.elykia.sale.web.dto.StockRequestOrderImpactDto;
import com.optimize.elykia.tontine.domain.StockTontineRequest;
import com.optimize.elykia.tontine.domain.StockTontineRequestDeliveryLink;
import com.optimize.elykia.tontine.domain.StockTontineRequestItem;
import com.optimize.elykia.tontine.domain.StockTontineRequestItemSource;
import com.optimize.elykia.tontine.domain.TontineDelivery;
import com.optimize.elykia.tontine.domain.TontineDeliveryItem;
import com.optimize.elykia.sale.domain.StockRequestStatus;
import com.optimize.elykia.tontine.infrastructure.persistence.StockTontineRequestDeliveryLinkRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.StockTontineRequestItemSourceRepository;
import com.optimize.elykia.tontine.application.StockTontineRequestService;
import com.optimize.elykia.tontine.domain.TontineStockRequestSlices;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Garde les demandes de stock d'accord avec une commande tontine quand ses articles changent.
 * <ul>
 *   <li>La demande ne contient que cette commande : elle est annulée.</li>
 *   <li>La demande regroupe d'autres commandes : seule cette commande en sort, les autres restent.</li>
 *   <li>La demande est déjà livrée : le stock est parti, elle reste telle quelle.</li>
 * </ul>
 * La commande peut ensuite entrer dans une nouvelle demande de stock.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class TontineOrderStockRequestSync {

    private final StockTontineRequestDeliveryLinkRepository linkRepository;
    private final StockTontineRequestItemSourceRepository sourceRepository;
    private final StockTontineRequestService stockTontineRequestService;
    private final com.optimize.elykia.commercialstock.api.CommercialStockRequestFacade commercialStockRequestFacade;
    private final EntityManager entityManager;

    /** Ce que la modification de la commande ferait, sans rien changer. */
    @Transactional(readOnly = true)
    public StockRequestOrderImpactDto.Summary preview(Long deliveryId) {
        List<StockRequestOrderImpactDto> impacts = new ArrayList<>();
        for (StockTontineRequestDeliveryLink link : linkRepository.findByDeliveryId(deliveryId)) {
            if (link.getStockTontineRequest() != null) {
                StockTontineRequest request = link.getStockTontineRequest();
                String action = actionFor(request.getStatus(), linkRepository.findByStockRequestId(request.getId()).size());
                if (action != null) {
                    impacts.add(impact(request, action));
                }
            } else if (link.getCommercialStockRequestId() != null) {
                var view = commercialStockRequestFacade.getRequestById(link.getCommercialStockRequestId());
                String action = unifiedAction(view.status());
                if (action != null) {
                    impacts.add(unifiedImpact(view, action));
                }
            }
        }
        return summary(impacts);
    }

    /**
     * À appeler avant de supprimer les anciennes lignes de la commande : les parts de demande
     * qui les citent sont retirées d'abord.
     */
    public StockRequestOrderImpactDto.Summary detach(TontineDelivery delivery) {
        return detach(delivery, false);
    }

    /**
     * Annulation d'une commande : une demande déjà livrée garde ses parts, ses quantités et son statut.
     * Seul le lien actif est retiré, pour que l'index unique autorise une nouvelle commande.
     */
    public StockRequestOrderImpactDto.Summary detachForCancellation(TontineDelivery delivery) {
        return detach(delivery, true);
    }

    private StockRequestOrderImpactDto.Summary detach(TontineDelivery delivery, boolean cancellation) {
        Long deliveryId = delivery.getId();
        List<StockRequestOrderImpactDto> impacts = new ArrayList<>();
        for (StockTontineRequestDeliveryLink link : linkRepository.findByDeliveryId(deliveryId)) {
            if (link.getStockTontineRequest() == null && link.getCommercialStockRequestId() != null) {
                impacts.addAll(detachUnified(link, cancellation));
                continue;
            }
            if (link.getStockTontineRequest() == null) {
                continue;
            }
            StockTontineRequest request = stockTontineRequestService.getById(link.getStockTontineRequest().getId());
            StockRequestStatus status = request.getStatus();
            int linkCount = linkRepository.findByStockRequestId(request.getId()).size();
            String action = actionFor(status, linkCount);
            if (StockRequestOrderImpactDto.CANCEL.equals(action)) {
                dropSources(request, deliveryId);
                stockTontineRequestService.cancelBecauseOrderChanged(request);
                impacts.add(impact(request, StockRequestOrderImpactDto.CANCEL));
            } else if (StockRequestOrderImpactDto.REMOVE_ORDER.equals(action)) {
                boolean emptied = removeOrder(request, delivery);
                linkRepository.delete(link);
                if (emptied) {
                    stockTontineRequestService.cancelBecauseOrderChanged(request);
                    impacts.add(impact(request, StockRequestOrderImpactDto.CANCEL));
                } else {
                    stockTontineRequestService.update(request);
                    impacts.add(impact(request, StockRequestOrderImpactDto.REMOVE_ORDER));
                }
            } else {
                if (cancellation && status == StockRequestStatus.DELIVERED) {
                    // L'index unique des liens actifs exige DELETED ; les parts restent la trace de la sortie.
                    link.setState(com.optimize.common.entities.enums.State.DELETED);
                    linkRepository.save(link);
                } else {
                    dropSources(request, deliveryId);
                }
                if (action != null) {
                    impacts.add(impact(request, action));
                }
            }
        }
        // Filet : aucune part de demande ne doit citer une ligne qui va disparaître.
        // À l'annulation, les lignes de la commande restent : les parts d'une sortie déjà livrée aussi.
        for (StockTontineRequestItemSource source : sourceRepository.findByDeliveryId(deliveryId)) {
            if (cancellation && source.getRequestItem() != null
                    && source.getRequestItem().getStockTontineRequest() != null
                    && source.getRequestItem().getStockTontineRequest().getStatus() == StockRequestStatus.DELIVERED) {
                continue;
            }
            source.getRequestItem().getSources().remove(source);
        }
        entityManager.flush();
        return summary(impacts);
    }

    private List<StockRequestOrderImpactDto> detachUnified(StockTontineRequestDeliveryLink link, boolean cancellation) {
        var view = commercialStockRequestFacade.getRequestById(link.getCommercialStockRequestId());
        String action = unifiedAction(view.status());
        List<StockRequestOrderImpactDto> impacts = new ArrayList<>();
        if (StockRequestOrderImpactDto.CANCEL.equals(action) || StockRequestOrderImpactDto.REMOVE_ORDER.equals(action)) {
            commercialStockRequestFacade.cancelRequest(view.id());
            for (StockTontineRequestDeliveryLink other : linkRepository.findByCommercialStockRequestId(view.id())) {
                other.setState(com.optimize.common.entities.enums.State.DELETED);
                linkRepository.save(other);
            }
            impacts.add(unifiedImpact(view, StockRequestOrderImpactDto.CANCEL));
        } else if (cancellation && view.status() == com.optimize.elykia.commercialstock.api.CommercialStockRequestStatus.DELIVERED) {
            link.setState(com.optimize.common.entities.enums.State.DELETED);
            linkRepository.save(link);
            impacts.add(unifiedImpact(view, StockRequestOrderImpactDto.UNCHANGED));
        } else if (action != null) {
            impacts.add(unifiedImpact(view, action));
        }
        return impacts;
    }

    private static String unifiedAction(com.optimize.elykia.commercialstock.api.CommercialStockRequestStatus status) {
        if (status == com.optimize.elykia.commercialstock.api.CommercialStockRequestStatus.CREATED
                || status == com.optimize.elykia.commercialstock.api.CommercialStockRequestStatus.VALIDATED
                || status == com.optimize.elykia.commercialstock.api.CommercialStockRequestStatus.PREPARED) {
            return StockRequestOrderImpactDto.CANCEL;
        }
        if (status == com.optimize.elykia.commercialstock.api.CommercialStockRequestStatus.DELIVERED) {
            return StockRequestOrderImpactDto.UNCHANGED;
        }
        return null;
    }

    private static StockRequestOrderImpactDto unifiedImpact(
            com.optimize.elykia.commercialstock.api.CommercialStockRequestFacade.CommercialStockRequestView view,
            String action) {
        return StockRequestOrderImpactDto.builder()
                .requestId(view.id())
                .reference(view.reference())
                .status(view.status() == null ? null : view.status().name())
                .action(action)
                .build();
    }

    private static String actionFor(StockRequestStatus status, int linkCount) {
        if (status == StockRequestStatus.CREATED || status == StockRequestStatus.VALIDATED) {
            return linkCount <= 1 ? StockRequestOrderImpactDto.CANCEL : StockRequestOrderImpactDto.REMOVE_ORDER;
        }
        if (status == StockRequestStatus.DELIVERED) {
            return StockRequestOrderImpactDto.UNCHANGED;
        }
        return null;
    }

    /** Retire la commande de la demande. Retourne {@code true} quand la demande se retrouve sans ligne. */
    private boolean removeOrder(StockTontineRequest request, TontineDelivery delivery) {
        Long deliveryId = delivery.getId();
        boolean hasSources = request.getItems().stream().anyMatch(item -> !item.getSources().isEmpty());
        if (hasSources) {
            for (StockTontineRequestItem item : new ArrayList<>(request.getItems())) {
                if (TontineStockRequestSlices.removeDeliveryContribution(item, deliveryId)) {
                    request.removeItem(item);
                }
            }
        } else {
            // Demande antérieure à V053 : on retire les unités de la commande, article par article.
            Map<Long, Integer> unitsByArticle = new LinkedHashMap<>();
            for (TontineDeliveryItem line : delivery.getItems()) {
                if (line.getArticles() != null && line.getQuantity() != null && line.getQuantity() > 0) {
                    unitsByArticle.merge(line.getArticles().getId(), line.getQuantity(), Integer::sum);
                }
            }
            for (StockTontineRequestItem item : new ArrayList<>(request.getItems())) {
                Integer units = item.getArticle() == null ? null : unitsByArticle.get(item.getArticle().getId());
                if (units == null || units <= 0) {
                    continue;
                }
                int available = item.getQuantity() == null ? 0 : item.getQuantity();
                int removed = Math.min(units, available);
                unitsByArticle.put(item.getArticle().getId(), units - removed);
                if (TontineStockRequestSlices.removeUnits(item, removed)) {
                    request.removeItem(item);
                }
            }
        }
        request.setTotalSalePrice(request.getItems().stream()
                .mapToDouble(TontineStockRequestSlices::saleAmount).sum());
        request.setTotalPurchasePrice(request.getItems().stream()
                .mapToDouble(item -> (item.getQuantity() == null ? 0 : item.getQuantity())
                        * (item.getPurchasePrice() == null ? 0.0 : item.getPurchasePrice()))
                .sum());
        return request.getItems().isEmpty();
    }

    private static void dropSources(StockTontineRequest request, Long deliveryId) {
        for (StockTontineRequestItem item : request.getItems()) {
            item.getSources().removeIf(source -> source.getDeliveryItem() != null
                    && source.getDeliveryItem().getDelivery() != null
                    && deliveryId.equals(source.getDeliveryItem().getDelivery().getId()));
        }
    }

    private static StockRequestOrderImpactDto impact(StockTontineRequest request, String action) {
        return StockRequestOrderImpactDto.builder()
                .requestId(request.getId())
                .reference(request.getReference())
                .status(request.getStatus() == null ? null : request.getStatus().name())
                .action(action)
                .build();
    }

    private static StockRequestOrderImpactDto.Summary summary(List<StockRequestOrderImpactDto> impacts) {
        return StockRequestOrderImpactDto.Summary.builder()
                .requests(impacts)
                .message(message(impacts))
                .build();
    }

    static String message(List<StockRequestOrderImpactDto> impacts) {
        if (impacts.isEmpty()) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        String cancelled = refs(impacts, StockRequestOrderImpactDto.CANCEL);
        if (!cancelled.isEmpty()) {
            parts.add("La demande de stock " + cancelled + " sera annulée.");
        }
        String removed = refs(impacts, StockRequestOrderImpactDto.REMOVE_ORDER);
        if (!removed.isEmpty()) {
            parts.add("Cette commande sera retirée de la demande de stock " + removed
                    + " : les autres commandes y restent.");
        }
        String kept = refs(impacts, StockRequestOrderImpactDto.UNCHANGED);
        if (!kept.isEmpty()) {
            parts.add("La demande " + kept + " est déjà livrée : elle reste inchangée.");
        }
        if (!cancelled.isEmpty() || !removed.isEmpty()) {
            parts.add("Il faudra refaire une demande de stock pour cette commande.");
        }
        return String.join(" ", parts);
    }

    private static String refs(List<StockRequestOrderImpactDto> impacts, String action) {
        return impacts.stream()
                .filter(impact -> action.equals(impact.getAction()))
                .map(impact -> impact.getReference() == null ? "#" + impact.getRequestId() : impact.getReference())
                .collect(Collectors.joining(", "));
    }
}
