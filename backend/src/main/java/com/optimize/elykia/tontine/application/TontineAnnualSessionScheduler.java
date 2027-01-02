package com.optimize.elykia.tontine.application;

import com.optimize.elykia.organization.domain.Agency;
import com.optimize.elykia.organization.infrastructure.persistence.AgencyRepository;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

/**
 * Crée la session tontine de l'année en cours pour chaque agence active qui n'en a pas.
 * Composant à part : désactivé, il n'existe pas et ne sollicite pas le verrou en base.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "app.tontine.annual-session.auto-create", havingValue = "true", matchIfMissing = true)
public class TontineAnnualSessionScheduler {

    private final TontineService tontineService;
    private final AgencyRepository agencyRepository;
    private final Clock clock;

    public TontineAnnualSessionScheduler(TontineService tontineService, AgencyRepository agencyRepository, Clock clock) {
        this.tontineService = tontineService;
        this.agencyRepository = agencyRepository;
        this.clock = clock;
    }

    /** Au démarrage (serveur arrêté au 1er janvier, déploiement en cours d'année) puis chaque nuit. */
    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(cron = "0 5 0 * * ?")
    @SchedulerLock(name = "createAnnualTontineSessions", lockAtLeastFor = "PT1M", lockAtMostFor = "PT10M")
    public void createAnnualSessions() {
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
}
