package com.optimize.elykia.customer.infrastructure.scheduler;

import com.optimize.elykia.customer.application.CustomerActivityLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class CustomerActivityLogPurgeScheduler {

    private final CustomerActivityLogService activityLogService;

    /** Tous les jours à 03:40. */
    @Scheduled(cron = "0 40 3 * * *")
    @SchedulerLock(name = "purgeCustomerActivityLogs", lockAtLeastFor = "PT2M", lockAtMostFor = "PT1H")
    public void purge() {
        int deleted = activityLogService.purgeExpired();
        if (deleted > 0) {
            log.info("Purged {} customer activity log rows", deleted);
        }
    }
}
