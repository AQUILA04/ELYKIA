package com.optimize.elykia.carnet.infrastructure.persistence;

import com.optimize.common.entities.repository.GenericRepository;
import com.optimize.elykia.carnet.domain.RecoveryFieldVisit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface RecoveryFieldVisitRepository extends GenericRepository<RecoveryFieldVisit, Long> {

    Optional<RecoveryFieldVisit> findBySyncUid(UUID syncUid);

    List<RecoveryFieldVisit> findByCreditIdOrderByVisitDateDescIdDesc(Long creditId);

    @Query("SELECT v FROM RecoveryFieldVisit v " +
            "WHERE (:agencyId IS NULL OR v.agencyId = :agencyId) " +
            "AND (:rmUsername IS NULL OR v.recoveryManagerUsername = :rmUsername) " +
            "AND (:creditId IS NULL OR v.creditId = :creditId) " +
            "AND (:startDate IS NULL OR v.visitDate >= :startDate) " +
            "AND (:endDate IS NULL OR v.visitDate <= :endDate) " +
            "ORDER BY v.visitDate DESC, v.id DESC")
    Page<RecoveryFieldVisit> search(
            @Param("agencyId") Long agencyId,
            @Param("rmUsername") String rmUsername,
            @Param("creditId") Long creditId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            Pageable pageable);

    @Query("SELECT COUNT(DISTINCT v.creditId) FROM RecoveryFieldVisit v " +
            "WHERE v.recoveryManagerUsername = :rmUsername " +
            "AND v.visitDate = :visitDate " +
            "AND (:agencyId IS NULL OR v.agencyId = :agencyId)")
    long countDistinctCreditsVisitedOnDate(
            @Param("agencyId") Long agencyId,
            @Param("rmUsername") String rmUsername,
            @Param("visitDate") LocalDate visitDate);
}
