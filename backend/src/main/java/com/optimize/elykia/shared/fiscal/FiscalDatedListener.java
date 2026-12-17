package com.optimize.elykia.shared.fiscal;

import com.optimize.common.securities.security.agency.AgencyContext;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreRemove;
import jakarta.persistence.PreUpdate;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;

/**
 * Garde des ventes, de la tontine et du stock, quel que soit le chemin d'écriture.
 * L'année en cours n'est jamais close : seule une date antérieure est contrôlée.
 */
@Component
public class FiscalDatedListener {

    private final ObjectProvider<ClosedYearCheck> closedYears;
    private final ObjectProvider<Clock> clock;

    public FiscalDatedListener(ObjectProvider<ClosedYearCheck> closedYears, ObjectProvider<Clock> clock) {
        this.closedYears = closedYears;
        this.clock = clock;
    }

    @PrePersist
    @PreRemove
    public void onWrite(Object entity) {
        if (entity instanceof FiscalDated dated) {
            verify(dated);
        }
    }

    @PreUpdate
    public void onUpdate(Object entity) {
        if (entity instanceof FiscalDated dated && dated.fiscalCancelled()) {
            verify(dated);
        }
    }

    private void verify(FiscalDated dated) {
        LocalDate date = dated.fiscalDate();
        Clock now = clock.getIfAvailable();
        ClosedYearCheck check = closedYears.getIfAvailable();
        if (date == null || now == null || check == null || date.getYear() >= LocalDate.now(now).getYear()) {
            return;
        }
        Long agencyId = dated.fiscalAgencyId() != null ? dated.fiscalAgencyId() : AgencyContext.getCurrentAgencyId();
        check.ensureWritable(agencyId, date);
    }
}
