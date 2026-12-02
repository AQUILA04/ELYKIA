package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.elykia.finance.domain.CommercialCashDay;
import com.optimize.elykia.finance.domain.CommercialCashDayState;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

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

    /** Verrouille les journées ouvertes d'un commercial : deux versements simultanés ne ventilent pas deux fois les mêmes tranches. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select d from CommercialCashDay d
            where d.agencyId = :agencyId and d.commercialUsername = :commercial and d.state in :states
            order by d.businessDate asc
            """)
    List<CommercialCashDay> lockOpenDays(
            @Param("agencyId") Long agencyId,
            @Param("commercial") String commercial,
            @Param("states") Collection<CommercialCashDayState> states);

    @Query("""
            select distinct d.businessDate from CommercialCashDay d
            where d.agencyId = :agencyId and d.businessDate between :start and :end
            """)
    List<LocalDate> activeDates(
            @Param("agencyId") Long agencyId, @Param("start") LocalDate start, @Param("end") LocalDate end);

    Optional<CommercialCashDay> findFirstByCommercialUsernameOrderByBusinessDateDesc(String commercialUsername);

    List<CommercialCashDay> findByAgencyIdAndStateIn(Long agencyId, Collection<CommercialCashDayState> states);
}
