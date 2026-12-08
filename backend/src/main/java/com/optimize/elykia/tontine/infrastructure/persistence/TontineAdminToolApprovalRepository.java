package com.optimize.elykia.tontine.infrastructure.persistence;

import com.optimize.elykia.tontine.domain.TontineAdminToolApproval;
import com.optimize.elykia.tontine.domain.TontineAdminToolStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TontineAdminToolApprovalRepository extends JpaRepository<TontineAdminToolApproval, Long> {

    @Query("""
            SELECT a FROM TontineAdminToolApproval a
            WHERE (:agencyId IS NULL OR a.agencyId = :agencyId)
              AND (:status IS NULL OR a.status = :status)
            ORDER BY a.requestedAt DESC
            """)
    Page<TontineAdminToolApproval> search(
            @Param("agencyId") Long agencyId,
            @Param("status") TontineAdminToolStatus status,
            Pageable pageable);
}
