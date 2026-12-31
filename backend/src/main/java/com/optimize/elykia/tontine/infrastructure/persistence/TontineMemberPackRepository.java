package com.optimize.elykia.tontine.infrastructure.persistence;

import com.optimize.elykia.tontine.domain.TontineMemberPack;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TontineMemberPackRepository extends JpaRepository<TontineMemberPack, Long> {

    List<TontineMemberPack> findByTontineMemberIdAndEndedAtIsNullOrderById(Long tontineMemberId);

    List<TontineMemberPack> findByTontineMemberIdInAndEndedAtIsNull(java.util.Collection<Long> tontineMemberIds);

    List<TontineMemberPack> findByTontineMemberIdAndPackIdAndEndedAtIsNotNullOrderByEndedAtDesc(
            Long tontineMemberId, Long packId);
}
