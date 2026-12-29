package com.optimize.elykia.inventory.infrastructure.persistence;

import com.optimize.elykia.inventory.domain.PackOffer;
import com.optimize.elykia.inventory.domain.PackOperation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface PackOfferRepository extends JpaRepository<PackOffer, Long> {

    @Query("""
            SELECT o FROM PackOffer o
            WHERE (:operation IS NULL OR o.operation = :operation)
              AND (:agencyId IS NULL OR o.agencyId IS NULL OR o.agencyId = :agencyId)
            ORDER BY o.id DESC
            """)
    List<PackOffer> search(@Param("operation") PackOperation operation, @Param("agencyId") Long agencyId);

    @Query("""
            SELECT COUNT(o) > 0 FROM PackOffer o
            WHERE o.catalogPackVersionId = :versionId
              AND o.operation = :operation
              AND ((:agencyId IS NULL AND o.agencyId IS NULL) OR o.agencyId = :agencyId)
              AND ((CAST(:periodStart AS LocalDate) IS NULL AND o.periodStart IS NULL) OR o.periodStart = :periodStart)
            """)
    boolean existsSameScope(@Param("versionId") Long versionId,
                            @Param("operation") PackOperation operation,
                            @Param("agencyId") Long agencyId,
                            @Param("periodStart") LocalDate periodStart);
}
