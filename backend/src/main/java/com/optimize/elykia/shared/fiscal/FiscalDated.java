package com.optimize.elykia.shared.fiscal;

import java.time.LocalDate;

/** Écriture rattachée à un exercice par sa date. Aucune n'entre ni ne sort d'un exercice clos. */
public interface FiscalDated {

    /** Date qui rattache la ligne à un exercice ; nulle : la ligne est datée du jour. */
    LocalDate fiscalDate();

    /** Agence de la ligne ; nulle : agence courante. */
    default Long fiscalAgencyId() {
        return null;
    }

    /** Ligne annulée : l'annulation modifie les chiffres de son exercice. */
    default boolean fiscalCancelled() {
        return false;
    }
}
