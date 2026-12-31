package com.optimize.elykia.tontine.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;

/** Mises tontine réellement encaissées, lues par la paie. */
public interface PayrollTontineVolumeApi {

    Volume collections(Collection<String> commercialUsernames, LocalDate businessDate);

    /** Celles des mêmes collectes que le client a payées depuis l'application. */
    Volume onlineCollections(Collection<String> commercialUsernames, LocalDate businessDate);

    /** Droits d'adhésion (carnets) encaissés et non remboursés. */
    Volume membershipFees(Collection<String> commercialUsernames, LocalDate businessDate);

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
