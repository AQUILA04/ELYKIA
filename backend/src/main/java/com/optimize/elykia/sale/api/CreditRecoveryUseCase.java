package com.optimize.elykia.sale.api;

import com.optimize.elykia.sale.domain.Credit;
import com.optimize.elykia.sale.domain.CreditTimeline;
import com.optimize.elykia.sale.web.dto.CreditTimelineRespDto;

import java.time.LocalDate;
import java.util.List;

/**
 * Driving Port hexagonal unifié pour l'ensemble des flux de recouvrement des crédits :
 * saisie unitaire Web, TFJ Caisse Web, synchronisation Mobile, Chef de Recouvrement,
 * Mobile Money Espace Client, régularisation d'écart carnet, vente initiale comptant/tontine
 * et annulation/extourne.
 */
public interface CreditRecoveryUseCase {

    CreditTimeline recordRecovery(RecordRecoveryCommand command);

    /**
     * Même écriture que {@link #recordRecovery}, dans la transaction de l'appelant.
     * Un échec ultérieur de cette transaction annule aussi le recouvrement.
     */
    CreditTimeline recordRecoveryInCurrentTransaction(RecordRecoveryCommand command);

    BatchRecoveryResult recordRecoveryBatch(RecordRecoveryBatchCommand command);

    FieldControlCreditPosting recordFieldControlRecovery(FieldControlRecoveryCommand command);

    void publishFieldControlCash(FieldControlCreditPosting posting);

    CreditTimeline recordInitialSaleRecovery(Credit managedCredit, RecordRecoveryCommand command);

    CreditTimelineRespDto cancelRecovery(Long timelineId);

    /**
     * Libère la référence unique d'un recouvrement déjà annulé, pour qu'une nouvelle
     * imputation tontine puisse réutiliser la même clé après extourne.
     */
    void releaseCancelledRecoveryReference(Long timelineId);

    void reverseCollectionsForCancelledCashSale(Credit credit);

    /** Recouvrements actifs du crédit, du plus récent au plus ancien (jour d'opération puis id). */
    List<CreditTimeline> listActiveRecoveriesNewestFirst(Long creditId);

    /** Réenregistre un montant après alignement carnet, sur la journée de caisse indiquée. */
    CreditTimeline recordAlignmentRecovery(Long creditId, double amount, String reference, LocalDate operationDate);

    /** Restaure un recouvrement soft-deleted (retour arrière d'alignement carnet). */
    CreditTimeline restoreRecovery(Long timelineId);

    /**
     * Jour d'opération d'un recouvrement : jour comptable, sinon date d'opération, sinon de création.
     * Sans aucune date (jamais en pratique, la création est horodatée), {@link LocalDate#EPOCH} : le plus ancien.
     */
    static LocalDate resolveTimelineOperationDate(CreditTimeline timeline) {
        if (timeline == null) {
            return LocalDate.EPOCH;
        }
        if (timeline.getAccountingDate() != null) {
            return timeline.getAccountingDate();
        }
        if (timeline.getOperationDate() != null) {
            return timeline.getOperationDate().toLocalDate();
        }
        if (timeline.getCreatedDate() != null) {
            return timeline.getCreatedDate().toLocalDate();
        }
        return LocalDate.EPOCH;
    }
}
