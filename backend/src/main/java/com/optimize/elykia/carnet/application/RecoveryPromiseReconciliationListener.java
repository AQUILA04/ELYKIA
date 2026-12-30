package com.optimize.elykia.carnet.application;

import com.optimize.elykia.carnet.event.RecoveryManagerCreditCollectedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class RecoveryPromiseReconciliationListener {

    private final RecoveryVisitAndPromiseService visitAndPromiseService;

    @EventListener
    public void onRecoveryManagerCreditCollected(RecoveryManagerCreditCollectedEvent event) {
        if (event != null && event.creditId() != null && event.amountCollected() > 0) {
            visitAndPromiseService.reconcilePromisesOnPayment(event.creditId(), event.amountCollected());
        }
    }
}
