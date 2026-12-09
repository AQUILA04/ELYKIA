package com.optimize.elykia.tontine.application;

import com.optimize.elykia.sale.api.SaleDayClosureContributor;
import com.optimize.elykia.sale.web.dto.SaleDayCheckView;
import com.optimize.elykia.tontine.domain.TontineDeliveryConflictOutcome;
import com.optimize.elykia.tontine.domain.TontineRequestStatus;
import com.optimize.elykia.tontine.domain.TontineSyncItemType;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineCollectionCancelRequestRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineDeliveryConflictRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineSyncRejectionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * Lot 10 (§5.10 q. 14) : ajoute les trois lignes d'avertissement tontine à la clôture des ventes du jour.
 * Elles ne bloquent jamais la clôture des ventes ; elles sont tracées dans sa fiche.
 */
@Component
@RequiredArgsConstructor
public class TontineSaleDayClosureContributor implements SaleDayClosureContributor {

    private final TontineSyncRejectionRepository syncRejectionRepository;
    private final TontineCollectionCancelRequestRepository cancelRequestRepository;
    private final TontineDeliveryConflictRepository deliveryConflictRepository;

    @Override
    public List<SaleDayCheckView> additionalChecks(Long agencyId, LocalDate businessDate) {
        LocalDateTime start = businessDate.atStartOfDay();
        LocalDateTime end = businessDate.atTime(LocalTime.MAX);

        long unsyncedOrRejectedCollections = syncRejectionRepository
                .countByAgencyIdAndItemTypeAndRejectedAtBetweenAndResolvedAtIsNull(
                        agencyId, TontineSyncItemType.COLLECTION, start, end);

        long pendingCancellations = agencyId != null
                ? cancelRequestRepository.countByAgencyIdAndStatus(agencyId, TontineRequestStatus.PENDING)
                : cancelRequestRepository.countByStatus(TontineRequestStatus.PENDING);

        long rejectedDeliveries = syncRejectionRepository
                .countByAgencyIdAndItemTypeAndRejectedAtBetweenAndResolvedAtIsNull(
                        agencyId, TontineSyncItemType.DELIVERY, start, end)
                + syncRejectionRepository
                .countByAgencyIdAndItemTypeAndRejectedAtBetweenAndResolvedAtIsNull(
                        agencyId, TontineSyncItemType.ORDER, start, end)
                + deliveryConflictRepository.countByOutcomeAndFirstSeenAtGreaterThanEqual(
                        TontineDeliveryConflictOutcome.REJECTED, start);

        return List.of(
                new SaleDayCheckView(
                        "TONTINE_UNSYNCED_COLLECTIONS",
                        "Tontine : collectes du jour non synchronisées ou rejetées",
                        false,
                        unsyncedOrRejectedCollections == 0,
                        unsyncedOrRejectedCollections == 0
                                ? "Aucune collecte tontine rejetée sur la journée."
                                : unsyncedOrRejectedCollections + " collecte(s) tontine rejetée(s) à corriger par le commercial."),
                new SaleDayCheckView(
                        "TONTINE_PENDING_CANCELLATIONS",
                        "Tontine : demandes d'annulation de collecte en attente (ADM)",
                        false,
                        pendingCancellations == 0,
                        pendingCancellations == 0
                                ? "Aucune demande d'annulation en attente."
                                : pendingCancellations + " demande(s) d'annulation en attente chez l'administrateur."),
                new SaleDayCheckView(
                        "TONTINE_DELIVERY_ISSUES",
                        "Tontine : remises du jour non synchronisées ou rejetées",
                        false,
                        rejectedDeliveries == 0,
                        rejectedDeliveries == 0
                                ? "Aucune remise tontine rejetée ou en conflit sur la journée."
                                : rejectedDeliveries + " remise(s) / commande(s) tontine rejetée(s) à vérifier.")
        );
    }
}
