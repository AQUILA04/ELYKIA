package com.optimize.elykia.sale.infrastructure.persistence;

import com.optimize.elykia.sale.domain.SaleDayClosure;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface SaleDayClosureRepository extends JpaRepository<SaleDayClosure, Long> {
    Optional<SaleDayClosure> findByAgencyIdAndBusinessDate(Long agencyId, LocalDate businessDate);
    List<SaleDayClosure> findTop15ByAgencyIdOrderByBusinessDateDesc(Long agencyId);
}
