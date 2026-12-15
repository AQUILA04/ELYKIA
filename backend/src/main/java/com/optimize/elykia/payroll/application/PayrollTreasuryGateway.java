package com.optimize.elykia.payroll.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.finance.application.TreasuryLedgerService;
import com.optimize.elykia.finance.domain.TreasuryAccountKind;
import com.optimize.elykia.finance.domain.TreasuryMovement;
import com.optimize.elykia.finance.domain.TreasuryMovementNature;
import com.optimize.elykia.organization.domain.StaffPaymentMode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Point unique de sortie de trésorerie du module paie : avances, prêts, salaires et soldes de tout compte.
 * Le contrôle des fonds est assuré par {@link TreasuryLedgerService#post} (natures {@code REQUIRES_FUNDS}).
 */
@Component
@RequiredArgsConstructor
public class PayrollTreasuryGateway {

    private final TreasuryLedgerService treasury;

    /**
     * Décaisse {@code amount} depuis le compte correspondant au mode de paiement et retourne la référence du
     * mouvement (ou {@code null} si le mouvement existait déjà pour cette source).
     */
    public String disburse(
            Long agencyId,
            StaffPaymentMode mode,
            BigDecimal amount,
            TreasuryMovementNature nature,
            String sourceType,
            String sourceId,
            String reference,
            String note,
            String actor,
            LocalDate businessDate) {
        if (agencyId == null) {
            throw new CustomValidationException(
                    "Une agence est requise pour décaisser (aucune agence rattachée au collaborateur).");
        }
        Long accountId = treasury.accountId(agencyId, accountKind(mode));
        TreasuryMovement movement = treasury.post(
                agencyId, accountId, null, amount, nature, sourceType, sourceId,
                businessDate, reference, note, actor);
        return movement != null && movement.getId() != null ? "MVT-" + movement.getId() : null;
    }

    static TreasuryAccountKind accountKind(StaffPaymentMode mode) {
        StaffPaymentMode effective = mode != null ? mode : StaffPaymentMode.CASH;
        return switch (effective) {
            case CASH -> TreasuryAccountKind.COFFRE;
            case MOBILE_MONEY -> TreasuryAccountKind.FLOOZ;
            case BANK_TRANSFER -> TreasuryAccountKind.BANQUE;
        };
    }
}
