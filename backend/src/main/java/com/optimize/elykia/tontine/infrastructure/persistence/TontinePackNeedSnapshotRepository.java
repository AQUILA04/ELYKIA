package com.optimize.elykia.tontine.infrastructure.persistence;

import com.optimize.elykia.tontine.domain.TontinePackNeedSnapshot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface TontinePackNeedSnapshotRepository extends JpaRepository<TontinePackNeedSnapshot, Long> {
    List<TontinePackNeedSnapshot> findBySessionIdAndSnapshotDateOrderByToBuyQtyDesc(
            Long sessionId, LocalDate snapshotDate);

    Optional<TontinePackNeedSnapshot> findBySnapshotDateAndSessionIdAndAgencyIdAndArticleId(
            LocalDate snapshotDate, Long sessionId, Long agencyId, Long articleId);
}
