package com.optimize.elykia.inventory.infrastructure.persistence;

import com.optimize.elykia.inventory.domain.CatalogPackHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CatalogPackHistoryRepository extends JpaRepository<CatalogPackHistory, Long> {

    List<CatalogPackHistory> findByCatalogPackIdOrderByOccurredAtDesc(Long catalogPackId);
}
