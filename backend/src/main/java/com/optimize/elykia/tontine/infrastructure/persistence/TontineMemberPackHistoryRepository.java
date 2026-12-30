package com.optimize.elykia.tontine.infrastructure.persistence;

import com.optimize.elykia.tontine.domain.TontineMemberPackHistory;
import com.optimize.elykia.tontine.domain.TontinePackChangeStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TontineMemberPackHistoryRepository extends JpaRepository<TontineMemberPackHistory, Long> {
    List<TontineMemberPackHistory> findByTontineMemberIdOrderByOccurredAtDesc(Long tontineMemberId);

    java.util.Optional<TontineMemberPackHistory> findByRegularizationCollectionId(Long collectionId);

    List<TontineMemberPackHistory> findByStatusOrderByOccurredAtDesc(TontinePackChangeStatus status);

    boolean existsByTontineMemberIdAndStatus(Long tontineMemberId, TontinePackChangeStatus status);

    boolean existsByNewPackIdAndStatus(Long newPackId, TontinePackChangeStatus status);

    boolean existsByTontineMemberIdAndStatusIn(Long tontineMemberId,
            java.util.Collection<com.optimize.elykia.tontine.domain.TontinePackChangeStatus> statuses);
}
