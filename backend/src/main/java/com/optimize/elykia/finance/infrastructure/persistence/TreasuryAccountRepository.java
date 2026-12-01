package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.elykia.finance.domain.TreasuryAccount;
import com.optimize.elykia.finance.domain.TreasuryAccountKind;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TreasuryAccountRepository extends JpaRepository<TreasuryAccount, Long> {

    Optional<TreasuryAccount> findByAgencyIdAndKind(Long agencyId, TreasuryAccountKind kind);

    List<TreasuryAccount> findByAgencyIdAndActiveTrueOrderByIdAsc(Long agencyId);
}
