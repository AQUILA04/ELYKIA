package com.optimize.elykia.carnet.infrastructure.persistence;

import com.optimize.common.entities.repository.GenericRepository;
import com.optimize.elykia.carnet.domain.RecoveryPaymentPromise;
import com.optimize.elykia.carnet.domain.RecoveryPromiseStatus;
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
public interface RecoveryPaymentPromiseRepository extends GenericRepository<RecoveryPaymentPromise, Long> {

    Optional<RecoveryPaymentPromise> findBySyncUid(UUID syncUid);

    List<RecoveryPaymentPromise> findByCreditIdOrderByDueDateDescIdDesc(Long creditId);

    List<RecoveryPaymentPromise> findByCreditIdAndStatusOrderByDueDateAsc(Long creditId, RecoveryPromiseStatus status);

    List<RecoveryPaymentPromise> findByStatusAndDueDateBefore(RecoveryPromiseStatus status, LocalDate date);

    @Query("SELECT p FROM RecoveryPaymentPromise p " +
            "WHERE (:agencyId IS NULL OR p.agencyId = :agencyId) " +
            "AND (:rmUsername IS NULL OR p.recoveryManagerUsername = :rmUsername) " +
            "AND (:commercialUsername IS NULL OR p.commercialUsername = :commercialUsername) " +
            "AND (:status IS NULL OR p.status = :status) " +
            "AND (:dueFrom IS NULL OR p.dueDate >= :dueFrom) " +
            "AND (:dueTo IS NULL OR p.dueDate <= :dueTo) " +
            "ORDER BY p.dueDate ASC, p.id DESC")
    Page<RecoveryPaymentPromise> search(
            @Param("agencyId") Long agencyId,
            @Param("rmUsername") String rmUsername,
            @Param("commercialUsername") String commercialUsername,
            @Param("status") RecoveryPromiseStatus status,
            @Param("dueFrom") LocalDate dueFrom,
            @Param("dueTo") LocalDate dueTo,
            Pageable pageable);

    @Query("SELECT COUNT(p) FROM RecoveryPaymentPromise p " +
            "WHERE (:agencyId IS NULL OR p.agencyId = :agencyId) " +
            "AND (:rmUsername IS NULL OR p.recoveryManagerUsername = :rmUsername) " +
            "AND p.status = :status " +
            "AND p.dueDate <= :dueDate")
    long countByStatusUpToDate(
            @Param("agencyId") Long agencyId,
            @Param("rmUsername") String rmUsername,
            @Param("status") RecoveryPromiseStatus status,
            @Param("dueDate") LocalDate dueDate);

    @Query("SELECT p.commercialUsername, COUNT(p) FROM RecoveryPaymentPromise p " +
            "WHERE (:agencyId IS NULL OR p.agencyId = :agencyId) " +
            "AND p.status = com.optimize.elykia.carnet.domain.RecoveryPromiseStatus.BROKEN " +
            "GROUP BY p.commercialUsername")
    List<Object[]> countBrokenByCommercial(@Param("agencyId") Long agencyId);
}
