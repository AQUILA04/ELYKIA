package com.optimize.elykia.core.config;

import com.optimize.elykia.core.service.sale.CreditReliquatAutoSettlementService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;

/**
 * Au démarrage, solde les crédits en cours déjà couverts par le reliquat client.
 * Idempotent : un second démarrage ne recrée ni timeline ni consommation.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class CreditReliquatAutoSettlementCatchUp implements ApplicationListener<ApplicationReadyEvent> {

    private final CreditReliquatAutoSettlementService settlementService;

    @Override
    public void onApplicationEvent(@NonNull ApplicationReadyEvent event) {
        try {
            int settled = settlementService.catchUpCoveredCredits();
            log.info("Rattrapage des crédits couverts par le reliquat terminé, soldés={}", settled);
        } catch (RuntimeException e) {
            log.error("Rattrapage des crédits couverts par le reliquat en échec: {}", e.getMessage(), e);
        }
    }
}
