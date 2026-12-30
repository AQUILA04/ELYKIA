package com.optimize.elykia.tontine.infrastructure.persistence;

import com.optimize.elykia.tontine.domain.TontinePack;
import com.optimize.elykia.tontine.domain.TontinePackStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface TontinePackRepository extends JpaRepository<TontinePack, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM TontinePack p WHERE p.id = :id")
    Optional<TontinePack> findByIdForUpdate(@Param("id") Long id);

    boolean existsByTontineSessionIdAndCodeIgnoreCaseAndStatusNot(
            Long tontineSessionId, String code, TontinePackStatus status);

    boolean existsByCatalogPackId(Long catalogPackId);

    boolean existsByCatalogPackVersionId(Long catalogPackVersionId);

    long countByCatalogPackId(Long catalogPackId);

    boolean existsByTontineSessionIdAndCatalogPackIdAndStatusNot(
            Long tontineSessionId, Long catalogPackId, TontinePackStatus status);

    List<TontinePack> findByTontineSessionIdOrderByPackPriceAsc(Long tontineSessionId);

    List<TontinePack> findByCatalogPackIdOrderByTontineSessionIdDesc(Long catalogPackId);

    List<TontinePack> findByTontineSessionIdAndStatusOrderByPackPriceAsc(
            Long tontineSessionId, TontinePackStatus status);

    @Query("""
            SELECT p FROM TontinePack p
            WHERE (:sessionId IS NULL OR p.tontineSessionId = :sessionId)
              AND (:status IS NULL OR p.status = :status)
            """)
    Page<TontinePack> search(
            @Param("sessionId") Long sessionId,
            @Param("status") TontinePackStatus status,
            Pageable pageable);
}
