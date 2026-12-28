package com.optimize.elykia.tontine.application;

import com.optimize.elykia.commercialstock.api.CommercialStockRequestValidatedEvent;
import com.optimize.elykia.commercialstock.api.StockActivityType;
import com.optimize.elykia.tontine.domain.StockTontineRequestDeliveryLink;
import com.optimize.elykia.tontine.domain.TontineDelivery;
import com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus;
import com.optimize.elykia.tontine.event.TontineStockRequestValidatedEvent;
import com.optimize.elykia.tontine.infrastructure.persistence.StockTontineRequestDeliveryLinkRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class TontineStockRequestValidatedListener {

    private final StockTontineRequestDeliveryLinkRepository linkRepository;
    private final TontineDeliveryService deliveryService;

    @EventListener
    public void onStockRequestValidated(TontineStockRequestValidatedEvent event) {
        if (event == null || event.getStockTontineRequestId() == null) {
            return;
        }
        List<Long> pendingIds = linkRepository.findByStockRequestId(event.getStockTontineRequestId()).stream()
                .map(StockTontineRequestDeliveryLink::getDelivery)
                .filter(delivery -> delivery != null
                        && delivery.getTontineMember() != null
                        && delivery.getTontineMember().getDeliveryStatus() != null
                        && delivery.getTontineMember().getDeliveryStatus().isAwaitingValidation())
                .map(TontineDelivery::getId)
                .distinct()
                .toList();
        if (pendingIds.isEmpty()) {
            log.debug("Aucune commande en attente de validation liée à la demande tontine {}", event.getStockTontineRequestId());
            return;
        }
        deliveryService.validateStillPending(pendingIds);
        log.info("Livraisons {} passées en VALIDATED suite à la validation de la demande tontine {}",
                pendingIds, event.getStockTontineRequestId());
    }

    @EventListener
    public void onUnifiedStockRequestValidated(CommercialStockRequestValidatedEvent event) {
        if (event == null || event.requestId() == null || event.activityType() != StockActivityType.TONTINE) {
            return;
        }
        List<Long> pendingIds = linkRepository.findByCommercialStockRequestId(event.requestId()).stream()
                .map(StockTontineRequestDeliveryLink::getDelivery)
                .filter(delivery -> delivery != null
                        && delivery.getTontineMember() != null
                        && delivery.getTontineMember().getDeliveryStatus() != null
                        && delivery.getTontineMember().getDeliveryStatus().isAwaitingValidation())
                .map(TontineDelivery::getId)
                .distinct()
                .toList();
        if (pendingIds.isEmpty()) {
            return;
        }
        deliveryService.validateStillPending(pendingIds);
        log.info("Livraisons {} passées en VALIDATED suite à la validation de la demande unifiée {}",
                pendingIds, event.requestId());
    }
}
