package com.optimize.common.securities.security.agency;

import com.optimize.common.entities.exception.CustomValidationException;

/**
 * Une écriture métier porte toujours une agence. Un traitement système sans
 * utilisateur courant reste légitime dès que la pièce ou le compte commercial
 * fournit l'agence. L'absence d'agence lève une erreur visible.
 */
public final class AgencyWriteAccess {

    private AgencyWriteAccess() {
    }

    public static Long requireAgency(Long explicitAgencyId) {
        Long agencyId = explicitAgencyId != null ? explicitAgencyId : AgencyContext.getCurrentAgencyId();
        if (agencyId == null) {
            throw new CustomValidationException(
                    "Choisissez l'agence de travail avant d'enregistrer cette opération.");
        }
        return agencyId;
    }
}
