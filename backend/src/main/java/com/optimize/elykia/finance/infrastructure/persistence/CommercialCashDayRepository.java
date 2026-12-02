package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.elykia.finance.domain.CommercialCashDay;
import com.optimize.elykia.finance.domain.CommercialCashDayState;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CommercialCashDayRepository extends JpaRepository<CommercialCashDay, Long> {

    Optional<CommercialCashDay> findByCommercialUsernameAndBusinessDate(String commercialUsername, LocalDate businessDate);

    Page<CommercialCashDay> findByAgencyIdAndBusinessDate(Long agencyId, LocalDate businessDate, Pageable pageable);

    List<CommercialCashDay> findAllByAgencyIdAndBusinessDate(Long agencyId, LocalDate businessDate);

    Page<CommercialCashDay> findByAgencyIdAndBusinessDateAndState(
            Long agencyId, LocalDate businessDate, CommercialCashDayState state, Pageable pageable);

    long countByAgencyIdAndBusinessDateAndStateIn(
            Long agencyId, LocalDate businessDate, Collection<CommercialCashDayState> states);

    List<CommercialCashDay> findByAgencyIdAndCommercialUsernameAndStateInOrderByBusinessDateAsc(
            Long agencyId, String commercialUsername, Collection<CommercialCashDayState> states);

    List<CommercialCashDay> findByAgencyIdAndStateIn(Long agencyId, Collection<CommercialCashDayState> states);
}
