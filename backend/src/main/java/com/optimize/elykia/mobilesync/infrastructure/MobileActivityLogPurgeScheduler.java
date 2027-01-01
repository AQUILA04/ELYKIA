package com.optimize.elykia.mobilesync.infrastructure;

import com.optimize.elykia.mobilesync.application.MobileActivityLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class MobileActivityLogPurgeScheduler {

    private final MobileActivityLogService activityLogService;

    /** Tous les jours à 03:50 GMT. */
    @Scheduled(cron = "0 50 3 * * *")
    @SchedulerLock(name = "purgeMobileActivityLogs", lockAtLeastFor = "PT2M", lockAtMostFor = "PT1H")
    public void purge() {
        int deleted = activityLogService.purgeExpired();
        if (deleted > 0) {
            log.info("Purged {} mobile activity log rows", deleted);
        }
    }
}
