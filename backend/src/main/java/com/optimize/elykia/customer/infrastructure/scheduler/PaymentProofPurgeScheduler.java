package com.optimize.elykia.customer.infrastructure.scheduler;

import com.optimize.elykia.customer.application.PaymentProofService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class PaymentProofPurgeScheduler {

    private final PaymentProofService paymentProofService;

    /** Tous les jours à 04:10 — justificatifs non rattachés (formulaires abandonnés). */
    @Scheduled(cron = "0 10 4 * * *")
    @SchedulerLock(name = "purgePaymentProofs", lockAtLeastFor = "PT2M", lockAtMostFor = "PT1H")
    public void purge() {
        int deleted = paymentProofService.purgeUnlinkedOlderThanRetention();
        if (deleted > 0) {
            log.info("Purged {} unlinked payment proofs", deleted);
        }
    }
}
