package com.optimize.elykia.sale.domain;

import org.springframework.util.StringUtils;

/**
 * Origine métier d'un recouvrement sur un {@link Credit}.
 * Remplace la distinction historique « mise normale vs mise spéciale » par une traçabilité
 * explicite du canal d'encaissement et de ses règles d'orchestration.
 */
public enum RecoverySource {
    WEB_SINGLE(true, true, true),
    WEB_TFJ_BATCH(true, false, true),
    MOBILE_SYNC(true, false, true),
    RECOVERY_MANAGER(true, true, true),
    MOBILE_MONEY(true, true, true),
    FIELD_CONTROL_ECART(false, false, false),
    /** Vente initiale. La vente comptant n'alimente pas le rapport commercial ; la remise tontine non plus. */
    INITIAL_SALE(false, false, false),
    /** Imputation d'une cotisation tontine déjà encaissée sur un crédit échu à la livraison. */
    TONTINE_CONTRIBUTION(false, false, false);

    private final boolean requiresCollectorOwnershipCheck;
    private final boolean supportsAutoReliquatClosure;
    private final boolean publishesCollectionEventImmediately;

    RecoverySource(
            boolean requiresCollectorOwnershipCheck,
            boolean supportsAutoReliquatClosure,
            boolean publishesCollectionEventImmediately) {
        this.requiresCollectorOwnershipCheck = requiresCollectorOwnershipCheck;
        this.supportsAutoReliquatClosure = supportsAutoReliquatClosure;
        this.publishesCollectionEventImmediately = publishesCollectionEventImmediately;
    }

    public boolean requiresCollectorOwnershipCheck() {
        return requiresCollectorOwnershipCheck;
    }

    public boolean supportsAutoReliquatClosure() {
        return supportsAutoReliquatClosure;
    }

    public boolean publishesCollectionEventImmediately() {
        return publishesCollectionEventImmediately;
    }

    /**
     * Une vente comptant est encaissée dans la caisse, pas dans le « à verser » du commercial.
     * Les autres origines qui publient un recouvrement continuent d'alimenter le rapport journalier.
     */
    public boolean publishesCommercialDailyReport(boolean cashSale) {
        return publishesCollectionEventImmediately && !cashSale;
    }

    public static RecoverySource fromStringOrDefault(String raw, RecoverySource defaultSource) {
        if (!StringUtils.hasText(raw)) {
            return defaultSource;
        }
        try {
            return RecoverySource.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ignored) {
            return defaultSource;
        }
    }
}
