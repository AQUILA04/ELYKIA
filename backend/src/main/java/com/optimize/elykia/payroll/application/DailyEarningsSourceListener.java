package com.optimize.elykia.payroll.application;

import com.optimize.elykia.customer.api.ClientBookletSoldEvent;
import com.optimize.elykia.finance.event.CashDepositChangedEvent;
import com.optimize.elykia.sale.api.PayrollSaleVolumeApi;
import com.optimize.elykia.sale.event.CreditCollectionCancelledEvent;
import com.optimize.elykia.sale.event.CreditCollectionEvent;
import com.optimize.elykia.sale.event.CreditStartedEvent;
import com.optimize.elykia.sale.event.SalePayrollTouchEvent;
import com.optimize.elykia.tontine.event.TontineCollectionCancelledEvent;
import com.optimize.elykia.tontine.event.TontineCollectionEvent;
import com.optimize.elykia.tontine.event.TontineMembershipFeeCashEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Clock;
import java.time.LocalDate;

/**
 * Après validation d'une vente ou d'une mise, recalcule le gain du jour.
 * L'échec du calcul est journalisé : il n'annule pas l'opération déjà enregistrée.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DailyEarningsSourceListener {

    private final DailyEarningsVolumeService volumeService;
    private final PayrollSaleVolumeApi saleVolumes;
    private final Clock clock;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onSaleTouch(SalePayrollTouchEvent event) {
        recompute(event.getCommercialUsername(), event.getBusinessDate(), event.getReference());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onCreditStarted(CreditStartedEvent event) {
        LocalDate day = saleVolumes.saleBusinessDate(event.getReference()).orElse(LocalDate.now(clock));
        recompute(event.getCollector(), day, event.getReference());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onCreditCollection(CreditCollectionEvent event) {
        LocalDate day = event.getOperationDate();
        if (day == null) {
            day = saleVolumes.recoveryBusinessDate(event.getRecoveryReference()).orElse(LocalDate.now(clock));
        }
        recompute(event.getCollector(), day, event.getRecoveryReference());
        recomputeRecoveryManager(day, event.getRecoveryReference());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onCreditCollectionCancelled(CreditCollectionCancelledEvent event) {
        LocalDate day = event.getOperationDate() != null ? event.getOperationDate() : LocalDate.now(clock);
        recompute(event.getCollector(), day, event.getRecoveryReference());
        recomputeRecoveryManager(day, event.getRecoveryReference());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onTontineCollection(TontineCollectionEvent event) {
        LocalDate day = event.getReceivedOn() != null ? event.getReceivedOn()
                : event.getCaptureDate() != null ? event.getCaptureDate()
                : LocalDate.now(clock);
        recompute(event.getCollector(), day, event.getCollectionReference());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onTontineCollectionCancelled(TontineCollectionCancelledEvent event) {
        LocalDate day = event.getReceivedOn() != null ? event.getReceivedOn()
                : event.getCaptureDate() != null ? event.getCaptureDate()
                : LocalDate.now(clock);
        recompute(event.getCollector(), day, event.getReference());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onMembershipFee(TontineMembershipFeeCashEvent event) {
        recompute(event.getCollector(), event.getBusinessDate(), "ADHESION-" + event.getPaymentId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onClientBookletSold(ClientBookletSoldEvent event) {
        recompute(event.getCommercialUsername(), event.getBusinessDate(), "CARNET");
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onCashDepositChanged(CashDepositChangedEvent event) {
        try {
            volumeService.refreshPending(event.commercialUsername(), event.earliestDate());
            // Le versement du commercial acquiert aussi la commission du chef qui a encaissé pour lui.
            saleVolumes.recoveryManagersFor(event.commercialUsername(), event.earliestDate().minusDays(31))
                    .forEach(manager -> volumeService.refreshPending(manager, event.earliestDate()));
        } catch (RuntimeException ex) {
            log.error("Échec de la mise à jour des commissions en attente de {}. Le versement est conservé.",
                    event.commercialUsername(), ex);
        }
    }

    private void recomputeRecoveryManager(LocalDate day, String reference) {
        saleVolumes.recoveryManagerOf(reference).ifPresent(manager -> recompute(manager, day, reference));
        // Le commercial du client a une part sur l'encaissement du chef.
        saleVolumes.recoveryCommercialOf(reference).ifPresent(commercial -> recompute(commercial, day, reference));
    }

    private void recompute(String collector, LocalDate day, String reference) {
        try {
            volumeService.recomputeForCollector(collector, day);
        } catch (RuntimeException ex) {
            log.error("Échec du recalcul du gain du {} pour {} (pièce {}). L'opération source est conservée.",
                    day, collector, reference, ex);
        }
    }
}
