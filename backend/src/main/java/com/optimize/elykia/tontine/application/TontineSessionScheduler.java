package com.optimize.elykia.tontine.application;

import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Planificateur de clôture automatique des sessions tontine, session par session et agence par agence,
 * déléguant à {@link TontineSessionClosureService} (décision q. 4, horloge injectée).
 */
@Slf4j
@Component
public class TontineSessionScheduler {

    private final TontineSessionClosureService closureService;

    public TontineSessionScheduler(TontineSessionClosureService closureService) {
        this.closureService = closureService;
    }

    /** 01h00 — clôture automatique des sessions tontine ayant dépassé leur date de fin effective. */
    @Scheduled(cron = "0 0 1 * * ?")
    @SchedulerLock(name = "closeExpiredTontineSessions", lockAtLeastFor = "PT1M", lockAtMostFor = "PT1H")
    public void closeExpiredTontineSessions() {
        long start = System.currentTimeMillis();
        int closed = closureService.closeExpiredSessions();
        log.info("closeExpiredTontineSessions terminé : {} session(s) clôturée(s) en {} ms",
                closed, System.currentTimeMillis() - start);
    }
}
