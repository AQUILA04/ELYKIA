package com.optimize.elykia.bi.infrastructure.scheduler;

import com.optimize.elykia.inventory.application.ArticlesService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.optimize.common.securities.config.RunOnEveryInstance;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class MetricsScheduler {

    private final ArticlesService articlesService;

    /** Évite des gauges vides sur une instance fraîchement démarrée jusqu'au prochain quart d'heure. */
    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        updateStockMetricsGauges();
    }

    /**
     * Met à jour les gauges Prometheus toutes les 15 minutes (réduit la charge CPU continue).
     * Sans verrou : Prometheus lit chaque instance, et les gauges sont locales à l'instance.
     */
    @Scheduled(cron = "0 */15 * * * *")
    @RunOnEveryInstance
    public void updateStockMetricsGauges() {
        long start = System.currentTimeMillis();
        try {
            articlesService.getStockMetrics();
            log.debug("Gauges stock Prometheus mises à jour en {} ms", System.currentTimeMillis() - start);
        } catch (Exception e) {
            log.error("Erreur lors de la mise à jour des gauges Prometheus après {} ms", System.currentTimeMillis() - start, e);
        }
    }
}
