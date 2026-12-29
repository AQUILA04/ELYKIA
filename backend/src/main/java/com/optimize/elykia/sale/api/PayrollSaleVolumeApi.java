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

    record Volume(BigDecimal amount, int operationCount) {
        public static Volume zero() {
            return new Volume(BigDecimal.ZERO, 0);
        }
    }
}
