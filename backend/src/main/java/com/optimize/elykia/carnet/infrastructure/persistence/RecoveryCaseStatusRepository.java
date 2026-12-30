package com.optimize.elykia.carnet.infrastructure.persistence;

import com.optimize.common.entities.repository.GenericRepository;
import com.optimize.elykia.carnet.domain.RecoveryCaseStage;
import com.optimize.elykia.carnet.domain.RecoveryCaseStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface RecoveryCaseStatusRepository extends GenericRepository<RecoveryCaseStatus, Long> {

    @Query("SELECT c FROM RecoveryCaseStatus c " +
            "WHERE (:agencyId IS NULL OR c.agencyId = :agencyId) " +
            "AND (:stage IS NULL OR c.stage = :stage) " +
            "AND (:rmUsername IS NULL OR c.assignedRmUsername = :rmUsername OR c.escalatedBy = :rmUsername) " +
            "AND (:commercialUsername IS NULL OR c.commercialUsername = :commercialUsername) " +
            "ORDER BY c.escalatedAt DESC NULLS LAST, c.creditId DESC")
    Page<RecoveryCaseStatus> search(
            @Param("agencyId") Long agencyId,
            @Param("stage") RecoveryCaseStage stage,
            @Param("rmUsername") String rmUsername,
            @Param("commercialUsername") String commercialUsername,
            Pageable pageable);
}
