package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.Parameter;
import com.optimize.common.securities.service.ParameterService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Lecture et mise à jour des paramètres métier du module Tontine (plan tontine_redesign §5.3, §5.7, §13 q. 10).
 */
@Service
@RequiredArgsConstructor
public class TontineSettings {

    public static final String ORDER_AUTO_VALIDATION = "TONTINE_ORDER_AUTO_VALIDATION";
    public static final String CATCHUP_MAX_DAYS = "TONTINE_CATCHUP_MAX_DAYS";
    public static final String DORMANT_DAYS = "TONTINE_DORMANT_DAYS";
    public static final String COLLECTION_MAX_FACTOR = "TONTINE_COLLECTION_MAX_FACTOR";
    public static final String AUTO_CLOSE_ENABLED = "TONTINE_AUTO_CLOSE_ENABLED";
    public static final String PACK_MIN_DAILY_STAKE = "TONTINE_PACK_MIN_DAILY_STAKE";
    public static final String PACK_MIN_MARGIN_PERCENT = "TONTINE_PACK_MIN_MARGIN_PERCENT";
    public static final String PACK_MARGIN_BLOCKING = "TONTINE_PACK_MARGIN_BLOCKING";
    public static final String PACK_SELECTION_DEADLINE_DAYS = "TONTINE_PACK_SELECTION_DEADLINE_DAYS";
    /** @deprecated V2-K5 : le mode découle de la mise du pack ({@code TontinePackSurplusService}). */
    @Deprecated(forRemoval = true)
    public static final String PACK_SURPLUS_MODE = "TONTINE_PACK_SURPLUS_MODE";
    public static final String PACK_INSUFFICIENT_MODE = "TONTINE_PACK_INSUFFICIENT_MODE";

    public static final String RM_ENROLMENT_DIRECT_ACCEPTANCE = "TONTINE_RM_ENROLMENT_DIRECT_ACCEPTANCE";

    public static final int DEFAULT_CATCHUP_MAX_DAYS = 7;
    public static final int DEFAULT_DORMANT_DAYS = 15;
    public static final int DEFAULT_COLLECTION_MAX_FACTOR = 5;
    public static final int DEFAULT_PACK_MIN_DAILY_STAKE =
            com.optimize.elykia.tontine.domain.TontineStakeRules.MIN_DAILY_STAKE;
    public static final int DEFAULT_PACK_MIN_MARGIN_PERCENT = 10;
    public static final int DEFAULT_PACK_SELECTION_DEADLINE_DAYS = 30;

    private final ParameterService parameterService;

    public boolean isOrderAutoValidation() {
        return parameterService.isEnabled(ORDER_AUTO_VALIDATION);
    }

    public boolean isRmEnrolmentDirectAcceptance() {
        return parameterService.isEnabled(RM_ENROLMENT_DIRECT_ACCEPTANCE);
    }

    public void setRmEnrolmentDirectAcceptance(boolean enabled) {
        upsert(RM_ENROLMENT_DIRECT_ACCEPTANCE, String.valueOf(enabled),
                "Tontine. Activé : une inscription du chef de recouvrement est prise en charge sans attendre le commercial.");
    }

    public int catchupMaxDays() {
        return readNonNegativeInt(CATCHUP_MAX_DAYS, DEFAULT_CATCHUP_MAX_DAYS);
    }

    public int dormantDays() {
        return readPositiveInt(DORMANT_DAYS, DEFAULT_DORMANT_DAYS);
    }

    public int collectionMaxFactor() {
        return readNonNegativeInt(COLLECTION_MAX_FACTOR, DEFAULT_COLLECTION_MAX_FACTOR);
    }

    public boolean isAutoCloseEnabled() {
        String raw = parameterService.getValue(AUTO_CLOSE_ENABLED);
        if (raw == null || raw.isBlank()) {
            return true;
        }
        return Boolean.parseBoolean(raw.trim());
    }

    public java.math.BigDecimal packMinDailyStake() {
        // Le paramètre peut relever le minimum d'un pack, jamais le descendre sous le minimum commun.
        return java.math.BigDecimal.valueOf(Math.max(
                com.optimize.elykia.tontine.domain.TontineStakeRules.MIN_DAILY_STAKE,
                readPositiveInt(PACK_MIN_DAILY_STAKE, DEFAULT_PACK_MIN_DAILY_STAKE)));
    }

    public int packMinMarginPercent() {
        return readNonNegativeInt(PACK_MIN_MARGIN_PERCENT, DEFAULT_PACK_MIN_MARGIN_PERCENT);
    }

    public boolean isPackMarginBlocking() {
        return parameterService.isEnabled(PACK_MARGIN_BLOCKING);
    }

    public int packSelectionDeadlineDays() {
        return readNonNegativeInt(PACK_SELECTION_DEADLINE_DAYS, DEFAULT_PACK_SELECTION_DEADLINE_DAYS);
    }

    @Deprecated(forRemoval = true)
    public String packSurplusMode() {
        String raw = parameterService.getValue(PACK_SURPLUS_MODE);
        return raw != null && !raw.isBlank() ? raw.trim().toUpperCase() : "ACCOUNT";
    }

    public String packInsufficientMode() {
        String raw = parameterService.getValue(PACK_INSUFFICIENT_MODE);
        return raw != null && !raw.isBlank() ? raw.trim().toUpperCase() : "TOPUP_OR_LOWER_PACK";
    }

    public TontineSettingsSnapshot snapshot() {
        return new TontineSettingsSnapshot(
                isOrderAutoValidation(),
                catchupMaxDays(),
                dormantDays(),
                collectionMaxFactor(),
                isAutoCloseEnabled(),
                "V3");
    }

    public TontineSettingsSnapshot update(
            Boolean orderAutoValidation,
            Integer catchupMaxDays,
            Integer dormantDays,
            Integer collectionMaxFactor,
            Boolean autoCloseEnabled) {
        if (catchupMaxDays != null) {
            if (catchupMaxDays < 0 || catchupMaxDays > 365) {
                throw new CustomValidationException("L'ancienneté maximale de rattrapage doit être comprise entre 0 et 365 jours.");
            }
            upsert(CATCHUP_MAX_DAYS, String.valueOf(catchupMaxDays),
                    "Tontine. Ancienneté maximale (en jours) d'un rattrapage de cotisation. 0 = illimité.");
        }
        if (dormantDays != null) {
            if (dormantDays < 1 || dormantDays > 365) {
                throw new CustomValidationException("Le seuil membre dormant doit être compris entre 1 et 365 jours.");
            }
            upsert(DORMANT_DAYS, String.valueOf(dormantDays),
                    "Tontine. Nombre de jours sans cotisation à partir duquel un membre actif est signalé dormant.");
        }
        if (collectionMaxFactor != null) {
            if (collectionMaxFactor < 0 || collectionMaxFactor > 100) {
                throw new CustomValidationException("Le plafond de collecte doit être compris entre 0 et 100 fois la mise.");
            }
            upsert(COLLECTION_MAX_FACTOR, String.valueOf(collectionMaxFactor),
                    "Tontine. Plafond d'une collecte exprimé en multiple de la mise journalière du membre (5 = 5× la mise). 0 = sans plafond.");
        }
        if (orderAutoValidation != null) {
            upsert(ORDER_AUTO_VALIDATION, String.valueOf(orderAutoValidation),
                    "Commandes tontine. Activé : toute commande créée passe directement au statut Validée.");
        }
        if (autoCloseEnabled != null) {
            upsert(AUTO_CLOSE_ENABLED, String.valueOf(autoCloseEnabled),
                    "Tontine. Active la clôture automatique des sessions à leur date de fin de collecte.");
        }
        return snapshot();
    }

    private void upsert(String key, String value, String description) {
        Parameter existing = parameterService.findByKey(key).orElse(null);
        if (existing == null) {
            Parameter created = new Parameter();
            created.setKey(key);
            created.setValue(value);
            created.setDescription(description);
            parameterService.create(created);
        } else {
            parameterService.update(existing.getId(), value, description);
        }
    }

    private int readNonNegativeInt(String key, int fallback) {
        String raw = parameterService.getValue(key);
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            int parsed = Integer.parseInt(raw.trim());
            return Math.max(0, parsed);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private int readPositiveInt(String key, int fallback) {
        int val = readNonNegativeInt(key, fallback);
        return val <= 0 ? fallback : val;
    }

    public record TontineSettingsSnapshot(
            boolean orderAutoValidation,
            int catchupMaxDays,
            int dormantDays,
            int collectionMaxFactor,
            boolean autoCloseEnabled,
            String societySharePolicy) {
    }
}
