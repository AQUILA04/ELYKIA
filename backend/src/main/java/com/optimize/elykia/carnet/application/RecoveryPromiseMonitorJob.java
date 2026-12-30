package com.optimize.elykia.carnet.application;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Job quotidien (06h30 GMT) marquant BROKEN les promesses de paiement échues non honorées
 * et notifiant les chefs de recouvrement concernés.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class RecoveryPromiseMonitorJob {

    private final RecoveryVisitAndPromiseService visitAndPromiseService;

    @Scheduled(cron = "0 30 6 * * *", zone = "Africa/Lome")
    @SchedulerLock(name = "recovery_promise_monitor_job", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void monitorOverduePromises() {
        int broken = visitAndPromiseService.markOverduePromisesBroken();
        if (broken > 0) {
            log.info("RecoveryPromiseMonitorJob: {} promesse(s) marquée(s) BROKEN", broken);
        }
    }
}
