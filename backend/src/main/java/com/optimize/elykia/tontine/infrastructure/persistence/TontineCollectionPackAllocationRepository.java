package com.optimize.elykia.tontine.infrastructure.persistence;

import com.optimize.elykia.tontine.domain.TontineCollectionPackAllocation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface TontineCollectionPackAllocationRepository
        extends JpaRepository<TontineCollectionPackAllocation, Long> {

    /** Cotisations actives affectées à chaque liaison membre-pack : (memberPackId, total). */
    @Query("""
            select a.memberPackId, sum(a.amount) from TontineCollectionPackAllocation a
            where a.memberPackId in :memberPackIds
              and exists (select 1 from TontineCollection c where c.id = a.collectionId
                          and c.state = com.optimize.common.entities.enums.State.ENABLED)
            group by a.memberPackId
            """)
    List<Object[]> sumByMemberPack(@Param("memberPackIds") Collection<Long> memberPackIds);
}
