package com.optimize.elykia.tontine.infrastructure.persistence;

import com.optimize.elykia.tontine.domain.TontinePackHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TontinePackHistoryRepository extends JpaRepository<TontinePackHistory, Long> {
    List<TontinePackHistory> findByPackIdOrderByOccurredAtDesc(Long packId);
}
