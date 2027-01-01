package com.optimize.elykia.mobilesync.infrastructure;

import com.optimize.elykia.mobilesync.domain.MobileActivityLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.Set;
import java.util.UUID;

public interface MobileActivityLogRepository
        extends JpaRepository<MobileActivityLog, Long>, JpaSpecificationExecutor<MobileActivityLog> {

    @Query("SELECT e.eventId FROM MobileActivityLog e WHERE e.eventId IN :ids")
    Set<UUID> findExistingEventIds(@Param("ids") Collection<UUID> ids);

    @Modifying
    @Query("DELETE FROM MobileActivityLog e WHERE e.occurredAt < :cutoff")
    int deleteOlderThan(@Param("cutoff") Instant cutoff);
}
