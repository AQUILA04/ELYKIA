package com.optimize.elykia.sale.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Optional;

/**
 * Volumes réels lus par la paie. Aucune écriture. Les montants viennent des pièces
 * enregistrées, jamais d'une saisie manuelle de volumes.
 */
public interface PayrollSaleVolumeApi {

    Volume creditSales(Collection<String> commercialUsernames, LocalDate businessDate);

    Volume cashSales(Collection<String> commercialUsernames, LocalDate businessDate);

    Volume creditRecoveries(Collection<String> commercialUsernames, LocalDate businessDate);

    /** Encaissements faits par un chef de recouvrement, sur crédit dans les délais ({@code late=false}) ou échu. */
    Volume recoveryManagerCollections(Collection<String> recoveryManagerUsernames, LocalDate businessDate, boolean late);

    /** Chef qui a encaissé cette pièce, le cas échéant. */
    Optional<String> recoveryManagerOf(String recoveryReference);

    /** Chefs ayant encaissé pour ce commercial depuis la date donnée. */
    java.util.List<String> recoveryManagersFor(String commercialUsername, LocalDate from);

    Optional<LocalDate> saleBusinessDate(String saleReference);

    Optional<LocalDate> recoveryBusinessDate(String recoveryReference);

    /** Un encaissement, repéré par sa clé dans le registre « à verser ». */
    record Piece(String ledgerKey, BigDecimal amount) {}

    record Volume(BigDecimal amount, int operationCount, java.util.List<Piece> pieces) {
        public Volume(BigDecimal amount, int operationCount) {
            this(amount, operationCount, java.util.List.of());
        }

        public static Volume zero() {
            return new Volume(BigDecimal.ZERO, 0);
        }
    }
}
