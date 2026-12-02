package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.elykia.finance.domain.CashGap;
import com.optimize.elykia.finance.domain.CashGapStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface CashGapRepository extends JpaRepository<CashGap, Long> {

    Optional<CashGap> findByAgencyIdAndCommercialUsernameAndBusinessDate(
            Long agencyId, String commercialUsername, LocalDate businessDate);

    Page<CashGap> findByAgencyId(Long agencyId, Pageable pageable);

    List<CashGap> findByAgencyIdAndStatusNot(Long agencyId, CashGapStatus status);
}
