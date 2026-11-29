package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.common.entities.repository.GenericRepository;
import com.optimize.elykia.finance.domain.AgencyWeeklyDeposit;

public interface AgencyWeeklyDepositRepository extends GenericRepository<AgencyWeeklyDeposit, Long> {

    /** Tableau de bord Finance : dépôts d'agence d'un statut (ex. MANQUE) enregistrés depuis une date. */
    long countByDepositStatusAndCreatedDateGreaterThanEqual(
            com.optimize.elykia.finance.domain.DepositStatus status,
            java.time.LocalDateTime since);

    long countByCreatedDateGreaterThanEqual(java.time.LocalDateTime since);
}
