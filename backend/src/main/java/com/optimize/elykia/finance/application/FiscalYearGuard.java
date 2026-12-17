package com.optimize.elykia.finance.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.finance.infrastructure.persistence.FiscalYearAgencyClosureRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FiscalYearRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/** Garde unique : un exercice clos, pour l'agence ou l'entreprise, refuse toute écriture de l'année. */
@Component
public class FiscalYearGuard {

    private final FiscalYearRepository years;
    private final FiscalYearAgencyClosureRepository agencyClosures;

    public FiscalYearGuard(FiscalYearRepository years, FiscalYearAgencyClosureRepository agencyClosures) {
        this.years = years;
        this.agencyClosures = agencyClosures;
    }

    @Transactional(readOnly = true)
    public boolean isWritable(Long agencyId, LocalDate date) {
        return !years.existsByYearAndClosedAtIsNotNull(date.getYear())
                && !agencyClosures.existsByYearAndAgencyIdAndClosedAtIsNotNull(date.getYear(), agencyId);
    }

    @Transactional(readOnly = true)
    public void ensureWritable(Long agencyId, LocalDate date) {
        if (!isWritable(agencyId, date)) {
            throw new CustomValidationException("L'exercice " + date.getYear() + " est clos.");
        }
    }
}
