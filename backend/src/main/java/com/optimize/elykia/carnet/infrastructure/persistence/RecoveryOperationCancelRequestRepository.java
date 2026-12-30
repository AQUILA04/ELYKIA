package com.optimize.elykia.carnet.infrastructure.persistence;

import com.optimize.common.entities.repository.GenericRepository;
import com.optimize.elykia.carnet.domain.RecoveryOperationCancelRequest;
import com.optimize.elykia.carnet.domain.RmCancelRequestStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface RecoveryOperationCancelRequestRepository extends GenericRepository<RecoveryOperationCancelRequest, Long> {

    boolean existsByOperationIdAndStatus(Long operationId, RmCancelRequestStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM RecoveryOperationCancelRequest r WHERE r.id = :id")
    Optional<RecoveryOperationCancelRequest> lockById(@Param("id") Long id);

    @Query("SELECT r FROM RecoveryOperationCancelRequest r " +
            "WHERE (:agencyId IS NULL OR r.agencyId = :agencyId) " +
            "AND (:requestedBy IS NULL OR r.requestedBy = :requestedBy) " +
            "AND (:status IS NULL OR r.status = :status) " +
            "ORDER BY r.requestedAt DESC, r.id DESC")
    Page<RecoveryOperationCancelRequest> search(
            @Param("agencyId") Long agencyId,
            @Param("requestedBy") String requestedBy,
            @Param("status") RmCancelRequestStatus status,
            Pageable pageable);
}
