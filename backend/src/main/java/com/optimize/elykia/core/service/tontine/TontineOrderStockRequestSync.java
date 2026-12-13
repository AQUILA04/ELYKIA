package com.optimize.elykia.core.service.tontine;

import com.optimize.common.entities.enums.State;
import com.optimize.elykia.core.dto.StockRequestOrderImpactDto;
import com.optimize.elykia.core.entity.stock.StockTontineRequest;
import com.optimize.elykia.core.entity.stock.StockTontineRequestDeliveryLink;
import com.optimize.elykia.core.entity.stock.StockTontineRequestItem;
import com.optimize.elykia.core.entity.stock.StockTontineRequestItemSource;
import com.optimize.elykia.core.entity.tontine.TontineDelivery;
import com.optimize.elykia.core.entity.tontine.TontineDeliveryItem;
import com.optimize.elykia.core.enumaration.StockRequestStatus;
import com.optimize.elykia.core.repository.StockTontineRequestDeliveryLinkRepository;
import com.optimize.elykia.core.repository.StockTontineRequestItemSourceRepository;
import com.optimize.elykia.core.service.stock.StockTontineRequestService;
import com.optimize.elykia.core.util.TontineStockRequestSlices;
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
    private final EntityManager entityManager;

    /** Ce que la modification de la commande ferait, sans rien changer. */
    @Transactional(readOnly = true)
    public StockRequestOrderImpactDto.Summary preview(Long deliveryId) {
        List<StockRequestOrderImpactDto> impacts = new ArrayList<>();
        for (StockTontineRequestDeliveryLink link : linkRepository.findByDeliveryId(deliveryId)) {
            StockTontineRequest request = link.getStockTontineRequest();
            String action = actionFor(request.getStatus(), linkRepository.findByStockRequestId(request.getId()).size());
            if (action != null) {
                impacts.add(impact(request, action));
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
     * Annulation de la commande. Une demande pas encore livrée est annulée ou allégée comme à la
     * modification. Une demande déjà livrée ne change pas (articles, quantités, montants, statut,
     * parts) : seul son lien avec la commande est retiré, pour qu'elle ne figure plus dans
     * « Commandes liées ». Aucun retour de stock automatique.
     */
    public StockRequestOrderImpactDto.Summary detachForCancellation(TontineDelivery delivery) {
        return detach(delivery, true);
    }

    private StockRequestOrderImpactDto.Summary detach(TontineDelivery delivery, boolean cancelling) {
        Long deliveryId = delivery.getId();
        List<StockRequestOrderImpactDto> impacts = new ArrayList<>();
        for (StockTontineRequestDeliveryLink link : linkRepository.findByDeliveryId(deliveryId)) {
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
            } else if (cancelling && status == StockRequestStatus.DELIVERED) {
                // Le stock est sorti : la demande garde ses lignes et ses parts (historique).
                link.setState(State.DELETED);
                linkRepository.save(link);
                impacts.add(impact(request, action));
            } else {
                // Livrée, annulée ou refusée : la demande ne bouge, seules les citations disparaissent.
                dropSources(request, deliveryId);
                if (action != null) {
                    impacts.add(impact(request, action));
                }
            }
        }
        // Filet : aucune part de demande ne doit citer une ligne qui va disparaître.
        // À l'annulation les lignes de la commande restent : les parts d'une demande livrée sont conservées.
        for (StockTontineRequestItemSource source : sourceRepository.findByDeliveryId(deliveryId)) {
            if (cancelling && isDelivered(source)) {
                continue;
            }
            source.getRequestItem().getSources().remove(source);
        }
        entityManager.flush();
        return summary(impacts);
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

    private static boolean isDelivered(StockTontineRequestItemSource source) {
        StockTontineRequestItem item = source.getRequestItem();
        return item != null && item.getStockTontineRequest() != null
                && item.getStockTontineRequest().getStatus() == StockRequestStatus.DELIVERED;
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
