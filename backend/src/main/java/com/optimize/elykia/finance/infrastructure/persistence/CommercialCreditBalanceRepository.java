package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.elykia.finance.domain.CommercialCreditBalance;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CommercialCreditBalanceRepository extends JpaRepository<CommercialCreditBalance, Long> {

    Optional<CommercialCreditBalance> findByAgencyIdAndCommercialUsername(Long agencyId, String commercialUsername);

    List<CommercialCreditBalance> findByAgencyIdOrderByCommercialUsernameAsc(Long agencyId);
}
