package com.optimize.elykia.sale.application;

import com.optimize.common.securities.config.ClusterInitLock;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Rattrapage idempotent au démarrage : un crédit déjà couvert par le reliquat passe en soldé. */
@Component
public class CreditReliquatAutoSettlementCatchUp {

    private final CreditReliquatAutoSettlementService settlementService;
    private final ClusterInitLock clusterInitLock;

    public CreditReliquatAutoSettlementCatchUp(
            CreditReliquatAutoSettlementService settlementService,
            ClusterInitLock clusterInitLock) {
        this.settlementService = settlementService;
        this.clusterInitLock = clusterInitLock;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        clusterInitLock.run(() -> settlementService.catchUpCoveredCredits());
    }
}
