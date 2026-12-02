package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.elykia.finance.domain.TreasuryAccount;
import com.optimize.elykia.finance.domain.TreasuryAccountKind;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TreasuryAccountRepository extends JpaRepository<TreasuryAccount, Long> {

    /** Verrouille le compte pendant le contrôle de son solde : deux sorties simultanées ne le rendent pas négatif. */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select a from TreasuryAccount a where a.id = :id")
    Optional<TreasuryAccount> lockById(@org.springframework.data.repository.query.Param("id") Long id);

    Optional<TreasuryAccount> findByAgencyIdAndKind(Long agencyId, TreasuryAccountKind kind);

    List<TreasuryAccount> findByAgencyIdAndActiveTrueOrderByIdAsc(Long agencyId);
}
