package com.optimize.elykia.tontine.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;

/** Mises tontine réellement encaissées, lues par la paie. */
public interface PayrollTontineVolumeApi {

    Volume collections(Collection<String> commercialUsernames, LocalDate businessDate);

    record Volume(BigDecimal amount, int operationCount) {
        public static Volume zero() {
            return new Volume(BigDecimal.ZERO, 0);
        }
    }
}
