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
