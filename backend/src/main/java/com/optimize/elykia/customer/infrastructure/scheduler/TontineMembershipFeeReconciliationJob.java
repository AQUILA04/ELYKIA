package com.optimize.elykia.customer.infrastructure.scheduler;

import com.optimize.elykia.customer.application.CustomerMembershipFeePaymentService;
import com.optimize.elykia.tontine.application.TontineMembershipFeeService;
import com.optimize.elykia.tontine.domain.TontineMembershipFeePayment;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Rapproche les paiements de droit d'entrée encore en cours chez la gateway,
 * et expire les demandes dont la session n'accepte plus d'adhésion.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TontineMembershipFeeReconciliationJob {

    private final TontineMembershipFeeService feeService;
    private final CustomerMembershipFeePaymentService paymentService;

    @Scheduled(fixedDelayString = "${elykia.tontine.membership-fee-reconcile-ms:120000}")
    @SchedulerLock(name = "tontineMembershipFeeReconciliationJob", lockAtMostFor = "PT5M", lockAtLeastFor = "PT10S")
    public void reconcile() {
        feeService.expirePendingRequestsOfClosedSessions();
        for (TontineMembershipFeePayment payment : feeService.paymentsInProgress()) {
            try {
                paymentService.reconcile(payment);
            } catch (RuntimeException ex) {
                log.warn("Rapprochement du droit d'entrée {} reporté : {}", payment.getId(), ex.getMessage());
            }
        }
    }
}
