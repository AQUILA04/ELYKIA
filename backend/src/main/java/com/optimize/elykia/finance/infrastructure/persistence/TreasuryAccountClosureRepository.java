package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.elykia.finance.domain.TreasuryAccountClosure;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TreasuryAccountClosureRepository extends JpaRepository<TreasuryAccountClosure, Long> {

    Optional<TreasuryAccountClosure> findByAccountIdAndBusinessDate(Long accountId, LocalDate businessDate);

    Optional<TreasuryAccountClosure> findFirstByAccountIdOrderByBusinessDateDesc(Long accountId);

    List<TreasuryAccountClosure> findByAccountIdInAndBusinessDate(Collection<Long> accountIds, LocalDate businessDate);

    void deleteByAccountIdInAndBusinessDateAndClosedByAgencyClosureTrue(
            Collection<Long> accountIds, LocalDate businessDate);
}
