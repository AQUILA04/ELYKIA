package com.optimize.elykia.inventory.infrastructure.scheduler;

import com.optimize.common.securities.config.ClusterInitLock;
import com.optimize.elykia.inventory.application.StockPositionMetricsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Recalcule chaque nuit (et au démarrage, pour les positions existantes après V073) les sorties
 * moyennes, la couverture et l'état des positions magasin.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class StockPositionMetricsScheduler {

    private final StockPositionMetricsService metricsService;
    private final ClusterInitLock clusterInitLock;

    @Scheduled(cron = "0 30 0 * * *")
    @SchedulerLock(name = "recomputeStockPositionMetrics", lockAtLeastFor = "PT1M", lockAtMostFor = "PT30M")
    public void nightly() {
        run("nuit");
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        clusterInitLock.run(() -> run("démarrage"));
    }

    private void run(String trigger) {
        long start = System.currentTimeMillis();
        try {
            int count = metricsService.recomputeAll();
            log.info("Indicateurs des positions magasin recalculés ({}) : {} positions en {} ms",
                    trigger, count, System.currentTimeMillis() - start);
        } catch (Exception e) {
            log.error("Recalcul des indicateurs des positions magasin impossible ({})", trigger, e);
        }
    }
}
