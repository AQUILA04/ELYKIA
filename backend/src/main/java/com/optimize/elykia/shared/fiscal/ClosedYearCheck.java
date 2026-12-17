package com.optimize.elykia.shared.fiscal;

import java.time.LocalDate;

/** Port implémenté par Finance : refuse une date d'un exercice clos. */
public interface ClosedYearCheck {
    void ensureWritable(Long agencyId, LocalDate date);
}
