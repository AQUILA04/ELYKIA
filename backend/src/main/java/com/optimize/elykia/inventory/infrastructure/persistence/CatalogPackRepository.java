package com.optimize.elykia.inventory.infrastructure.persistence;

import com.optimize.elykia.inventory.domain.CatalogPack;
import com.optimize.elykia.inventory.domain.CatalogPackStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface CatalogPackRepository extends JpaRepository<CatalogPack, Long> {

    boolean existsByCodeIgnoreCase(String code);

    Optional<CatalogPack> findByCodeIgnoreCase(String code);

    @Query("""
            SELECT p FROM CatalogPack p
            WHERE (:status IS NULL OR p.status = :status)
              AND (:q IS NULL OR LOWER(p.code) LIKE LOWER(CONCAT('%', CAST(:q AS string), '%'))
                   OR LOWER(p.name) LIKE LOWER(CONCAT('%', CAST(:q AS string), '%')))
            """)
    Page<CatalogPack> search(
            @Param("status") CatalogPackStatus status,
            @Param("q") String q,
            Pageable pageable);
}
