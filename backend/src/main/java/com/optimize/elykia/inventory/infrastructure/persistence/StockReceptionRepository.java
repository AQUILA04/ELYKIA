package com.optimize.elykia.inventory.infrastructure.persistence;

import com.optimize.common.entities.repository.BaseRepository;
import com.optimize.elykia.inventory.web.dto.StockReceptionListDto;
import com.optimize.elykia.inventory.domain.StockReception;
import com.optimize.elykia.inventory.domain.ReceptionStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface StockReceptionRepository extends BaseRepository<StockReception, Long, Long> {
    String LIST_PROJECTION = """
            SELECT new com.optimize.elykia.inventory.web.dto.StockReceptionListDto(
                sr.id, sr.reference, sr.receptionDate, sr.receivedBy, sr.totalAmount, sr.status)
            FROM StockReception sr
            """;

    String STATUS_FILTER = " WHERE (:status IS NULL OR sr.status = :status)";

    Page<StockReception> findByReceptionDateBetween(LocalDate startDate, LocalDate endDate, Pageable pageable);

    Page<StockReception> findByReferenceContainingIgnoreCase(String reference, Pageable pageable);

    Page<StockReception> findByReceptionDate(LocalDate receptionDate, Pageable pageable);

    Page<StockReception> findByReferenceContainingIgnoreCaseAndReceptionDate(String reference, LocalDate receptionDate, Pageable pageable);

    @Query(LIST_PROJECTION + STATUS_FILTER)
    Page<StockReceptionListDto> findAllList(@Param("status") ReceptionStatus status, Pageable pageable);

    @Query(LIST_PROJECTION + STATUS_FILTER + " AND sr.receptionDate BETWEEN :startDate AND :endDate")
    Page<StockReceptionListDto> findListByReceptionDateBetween(
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("status") ReceptionStatus status,
            Pageable pageable);

    @Query(LIST_PROJECTION + STATUS_FILTER + " AND LOWER(sr.reference) LIKE LOWER(CONCAT('%', :reference, '%'))")
    Page<StockReceptionListDto> findListByReferenceContainingIgnoreCase(
            @Param("reference") String reference,
            @Param("status") ReceptionStatus status,
            Pageable pageable);

    @Query(LIST_PROJECTION + STATUS_FILTER + " AND sr.receptionDate = :receptionDate")
    Page<StockReceptionListDto> findListByReceptionDate(
            @Param("receptionDate") LocalDate receptionDate,
            @Param("status") ReceptionStatus status,
            Pageable pageable);

    @Query(LIST_PROJECTION + STATUS_FILTER + """
             AND LOWER(sr.reference) LIKE LOWER(CONCAT('%', :reference, '%'))
             AND sr.receptionDate = :receptionDate
            """)
    Page<StockReceptionListDto> findListByReferenceContainingIgnoreCaseAndReceptionDate(
            @Param("reference") String reference,
            @Param("receptionDate") LocalDate receptionDate,
            @Param("status") ReceptionStatus status,
            Pageable pageable);

    /**
     * Liste v2 par étape : {@code submitted} distingue, parmi les réceptions en attente, celles
     * soumises au responsable de celles encore en saisie.
     */
    @Query("""
            SELECT sr FROM StockReception sr
            WHERE (:agencyId IS NULL OR sr.agencyId = :agencyId)
              AND (:status IS NULL OR sr.status = :status)
              AND (:submitted IS NULL
                   OR (:submitted = TRUE AND sr.submittedAt IS NOT NULL)
                   OR (:submitted = FALSE AND sr.submittedAt IS NULL))
              AND (:supplierId IS NULL OR sr.supplierId = :supplierId)
              AND (:purchaseOrderId IS NULL OR sr.purchaseOrderId = :purchaseOrderId)
              AND (:q IS NULL OR :q = '' OR LOWER(sr.reference) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%'))
                   OR LOWER(COALESCE(sr.deliveryNoteNumber, '')) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%'))
                   OR LOWER(COALESCE(sr.invoiceNumber, '')) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%')))
            """)
    Page<StockReception> searchV2(
            @Param("agencyId") Long agencyId,
            @Param("status") ReceptionStatus status,
            @Param("submitted") Boolean submitted,
            @Param("supplierId") Long supplierId,
            @Param("purchaseOrderId") Long purchaseOrderId,
            @Param("q") String q,
            Pageable pageable);

    /** Compteurs des onglets : nombre par statut et, parmi eux, nombre soumis. */
    @Query("""
            SELECT sr.status, COUNT(sr), SUM(CASE WHEN sr.submittedAt IS NULL THEN 0 ELSE 1 END)
            FROM StockReception sr
            WHERE (:agencyId IS NULL OR sr.agencyId = :agencyId)
            GROUP BY sr.status
            """)
    List<Object[]> countByStatus(@Param("agencyId") Long agencyId);

    @Query("SELECT DISTINCT sr FROM StockReception sr " +
            "LEFT JOIN FETCH sr.items i " +
            "LEFT JOIN FETCH i.article " +
            "WHERE sr.id = :id")
    Optional<StockReception> findByIdWithItems(@Param("id") Long id);

    @Query("SELECT DISTINCT sr FROM StockReception sr " +
            "LEFT JOIN FETCH sr.items i " +
            "LEFT JOIN FETCH i.article " +
            "WHERE sr.receptionDate = :receptionDate")
    List<StockReception> findAllByReceptionDateWithItems(@Param("receptionDate") LocalDate receptionDate);
}
