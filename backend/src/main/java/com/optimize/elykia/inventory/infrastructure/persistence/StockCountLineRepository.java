package com.optimize.elykia.inventory.infrastructure.persistence;

import com.optimize.elykia.inventory.domain.StockCountLine;
import com.optimize.elykia.inventory.domain.StockCountLineStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface StockCountLineRepository extends JpaRepository<StockCountLine, Long> {

    List<StockCountLine> findByStockCountIdOrderByBinLocationAscIdAsc(Long countId);

    Optional<StockCountLine> findByIdAndStockCountId(Long lineId, Long countId);

    @Query("""
            SELECT l FROM StockCountLine l
            WHERE l.stockCount.id = :countId
              AND (:status IS NULL OR l.status = :status)
              AND (:bin IS NULL OR :bin = '' OR LOWER(COALESCE(l.binLocation, '')) LIKE LOWER(CONCAT('%', CAST(:bin AS String), '%')))
            """)
    Page<StockCountLine> searchLines(
            @Param("countId") Long countId,
            @Param("status") StockCountLineStatus status,
            @Param("bin") String bin,
            Pageable pageable);

    @Query("""
            SELECT l FROM StockCountLine l
            WHERE l.stockCount.id = :countId
              AND l.discrepancyQuantity IS NOT NULL
              AND l.discrepancyQuantity <> 0
            """)
    Page<StockCountLine> findDiscrepancies(@Param("countId") Long countId, Pageable pageable);

    long countByStockCountId(Long countId);

    long countByStockCountIdAndStatus(Long countId, StockCountLineStatus status);

    @Query("SELECT COUNT(l) FROM StockCountLine l WHERE l.stockCount.id = :countId AND l.discrepancyQuantity = 0")
    long countExactLines(@Param("countId") Long countId);

    @Query("SELECT COALESCE(SUM(l.discrepancyValue), 0) FROM StockCountLine l WHERE l.stockCount.id = :countId")
    Double sumNetDiscrepancyValue(@Param("countId") Long countId);

    @Query("SELECT COALESCE(SUM(ABS(l.discrepancyValue)), 0) FROM StockCountLine l WHERE l.stockCount.id = :countId")
    Double sumAbsDiscrepancyValue(@Param("countId") Long countId);
}
