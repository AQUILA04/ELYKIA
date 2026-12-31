package com.optimize.elykia.tontine.infrastructure.persistence;

import com.optimize.elykia.tontine.domain.TontineMemberPackChoice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface TontineMemberPackChoiceRepository extends JpaRepository<TontineMemberPackChoice, Long> {

    List<TontineMemberPackChoice> findByTontineMemberPackId(Long tontineMemberPackId);

    List<TontineMemberPackChoice> findByTontineMemberPackIdIn(Collection<Long> tontineMemberPackIds);
}
