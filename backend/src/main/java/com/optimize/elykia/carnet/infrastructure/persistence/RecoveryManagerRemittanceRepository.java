package com.optimize.elykia.carnet.infrastructure.persistence;

import com.optimize.common.entities.repository.GenericRepository;
import com.optimize.elykia.carnet.domain.RecoveryManagerRemittance;
import com.optimize.elykia.carnet.domain.RmRemittanceStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Optional;

@Repository
public interface RecoveryManagerRemittanceRepository extends GenericRepository<RecoveryManagerRemittance, Long> {

    boolean existsByAuthenticityCode(String authenticityCode);

    Optional<RecoveryManagerRemittance> findByAuthenticityCode(String authenticityCode);

    @Query("SELECT r FROM RecoveryManagerRemittance r " +
            "WHERE (:agencyId IS NULL OR r.agencyId = :agencyId) " +
            "AND (:rmUsername IS NULL OR r.recoveryManagerUsername = :rmUsername) " +
            "AND (:status IS NULL OR r.status = :status) " +
            "AND (:startDate IS NULL OR r.businessDate >= :startDate) " +
            "AND (:endDate IS NULL OR r.businessDate <= :endDate) " +
            "ORDER BY r.businessDate DESC, r.id DESC")
    Page<RecoveryManagerRemittance> search(
            @Param("agencyId") Long agencyId,
            @Param("rmUsername") String rmUsername,
            @Param("status") RmRemittanceStatus status,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            Pageable pageable);
}
