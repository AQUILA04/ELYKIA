package com.optimize.elykia.tontine.application;

import com.optimize.elykia.organization.domain.Agency;
import com.optimize.elykia.organization.infrastructure.persistence.AgencyRepository;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

/**
 * Planificateur de clôture automatique des sessions tontine, session par session et agence par agence,
 * déléguant à {@link TontineSessionClosureService} (décision q. 4, horloge injectée).
 */
@Slf4j
@Component
public class TontineSessionScheduler {

    private final TontineSessionClosureService closureService;

    private final TontineService tontineService;
    private final AgencyRepository agencyRepository;
    private final Clock clock;

    @Value("${app.tontine.annual-session.auto-create:true}")
    private boolean autoCreate;

    public TontineSessionScheduler(TontineSessionClosureService closureService, TontineService tontineService,
                                   AgencyRepository agencyRepository, Clock clock) {
        this.closureService = closureService;
        this.tontineService = tontineService;
        this.agencyRepository = agencyRepository;
        this.clock = clock;
    }

    /**
     * Crée la session annuelle de l'année en cours pour chaque agence active qui n'en a pas.
     * Au démarrage (serveur arrêté au 1er janvier, déploiement en cours d'année) puis chaque nuit.
     */
    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(cron = "0 5 0 * * ?")
    @SchedulerLock(name = "createAnnualTontineSessions", lockAtLeastFor = "PT1M", lockAtMostFor = "PT10M")
    public void createAnnualSessions() {
        if (!autoCreate) {
            return;
        }
        int year = LocalDate.now(clock).getYear();
        List<Long> agencyIds = agencyRepository.findAllByActiveTrue().stream().map(Agency::getId).toList();
        // Sans agence déclarée, une seule session commune.
        for (Long agencyId : agencyIds.isEmpty() ? Collections.singletonList((Long) null) : agencyIds) {
            try {
                tontineService.ensureAnnualSession(agencyId, year);
            } catch (RuntimeException exception) {
                log.error("Session annuelle {} non créée pour l'agence {}", year, agencyId, exception);
            }
        }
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
