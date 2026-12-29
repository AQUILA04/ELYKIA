package com.optimize.elykia.inventory.infrastructure.persistence;

import com.optimize.elykia.inventory.domain.CatalogPackVersion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CatalogPackVersionRepository extends JpaRepository<CatalogPackVersion, Long> {

    List<CatalogPackVersion> findByCatalogPackIdOrderByVersionNumberDesc(Long catalogPackId);

    Optional<CatalogPackVersion> findByCatalogPackIdAndVersionNumber(Long catalogPackId, int versionNumber);

    Optional<CatalogPackVersion> findFirstByCatalogPackIdOrderByVersionNumberDesc(Long catalogPackId);
}
