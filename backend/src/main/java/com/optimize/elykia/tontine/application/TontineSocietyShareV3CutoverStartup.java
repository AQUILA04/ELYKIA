package com.optimize.elykia.tontine.application;

import com.optimize.common.securities.config.ClusterInitLock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Au démarrage, lance ou reprend la bascule V3 avant de rouvrir les écritures tontine. */
@Component
@RequiredArgsConstructor
@Slf4j
public class TontineSocietyShareV3CutoverStartup {

    private final ClusterInitLock clusterInitLock;
    private final TontineSocietyShareV3CutoverService cutoverService;

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        try {
            clusterInitLock.run(cutoverService::startOrResume);
        } catch (RuntimeException e) {
            log.error("Bascule V3 de la part société impossible au démarrage", e);
        }
    }
}
