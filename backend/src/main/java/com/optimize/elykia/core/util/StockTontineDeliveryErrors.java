package com.optimize.elykia.core.util;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * Message renvoyé au magasinier quand la base refuse l'enregistrement
 * d'une livraison de stock tontine. Le texte SQL reste dans les journaux.
 */
public final class StockTontineDeliveryErrors {

    public static final String PERSISTENCE_MESSAGE =
            "La livraison n'a pas pu être enregistrée. Aucune quantité n'est sortie du stock. "
                    + "Réessayez, ou prévenez le gestionnaire si cela se reproduit.";

    private StockTontineDeliveryErrors() {
    }

    public static boolean isPersistenceConflict(Throwable error) {
        Throwable current = error;
        int guard = 0;
        while (current != null && guard++ < 20) {
            if (current instanceof DataIntegrityViolationException
                    || current instanceof ConstraintViolationException
                    || "org.postgresql.util.PSQLException".equals(current.getClass().getName())) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}
