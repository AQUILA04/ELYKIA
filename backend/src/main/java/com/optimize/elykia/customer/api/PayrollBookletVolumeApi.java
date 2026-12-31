package com.optimize.elykia.customer.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

/** Carnets des clients à crédit vendus, lus par la paie. */
public interface PayrollBookletVolumeApi {

    /** Une pièce par carnet ; la clé est celle de l'encaissement dans le registre « à verser ». */
    List<Piece> booklets(Collection<String> commercialUsernames, LocalDate businessDate);

    record Piece(String ledgerKey, BigDecimal amount) {}
}
