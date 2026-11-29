package com.optimize.elykia.inventory.infrastructure.persistence;

import com.optimize.elykia.inventory.domain.Supplier;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface SupplierRepository extends JpaRepository<Supplier, Long> {

    Optional<Supplier> findByCode(String code);

    boolean existsByCode(String code);

    @Query("""
            SELECT s FROM Supplier s
            WHERE (:activeOnly = false OR s.active = true)
              AND (:q IS NULL OR :q = '' OR LOWER(s.name) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%'))
                   OR LOWER(s.code) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%'))
                   OR LOWER(COALESCE(s.contactName, '')) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%')))
            """)
    Page<Supplier> search(
            @Param("q") String q,
            @Param("activeOnly") boolean activeOnly,
            Pageable pageable);
}
