package com.optimize.elykia.mobilesync.application;

import com.optimize.elykia.mobilesync.infrastructure.MobileSyncEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Purge nocturne des événements {@code mobile_sync_event} dépassant la fenêtre
 * de rétention (35 jours par défaut) et mise à jour de {@code oldest_available_seq}.
 * Protégé par {@link SchedulerLock} pour le déploiement multi-instances.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MobileSyncRetentionJob {

    private final MobileSyncEventRepository eventRepository;
    private final Clock clock;

    @Scheduled(cron = "0 30 2 * * *")
    @SchedulerLock(name = "mobileSyncEventRetentionJob", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    @Transactional
    public void purgeExpiredEvents() {
        var meta = eventRepository.loadMeta();
        int retentionDays = Math.max(1, meta.retentionDays());
        Instant now = Instant.now(clock);
        Instant cutoff = now.minus(retentionDays, ChronoUnit.DAYS);
        int deleted = eventRepository.purgeEventsOlderThan(cutoff, now);
        if (deleted > 0) {
            log.info("MobileSyncRetentionJob: purged {} event(s) older than {} days (cutoff={})",
                    deleted, retentionDays, cutoff);
        }
    }
}
