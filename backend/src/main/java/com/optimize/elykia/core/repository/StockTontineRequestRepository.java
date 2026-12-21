package com.optimize.elykia.core.repository;

import com.optimize.common.entities.repository.GenericRepository;
import com.optimize.elykia.core.entity.stock.StockTontineRequest;
import com.optimize.elykia.core.enumaration.StockRequestStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface StockTontineRequestRepository extends GenericRepository<StockTontineRequest, Long> {
    List<StockTontineRequest> findByCollector(String collector);

    List<StockTontineRequest> findByStatus(StockRequestStatus status);

    @Query("SELECT s FROM StockTontineRequest s WHERE s.collector = :collector AND s.status = :status")
    List<StockTontineRequest> findByCollectorAndStatus(@Param("collector") String collector,
            @Param("status") StockRequestStatus status);

    // Méthodes ajoutées pour alignement avec StockRequestRepository
    Page<StockTontineRequest> findByCollectorOrderByIdDesc(String collector, Pageable pageable);

    Page<StockTontineRequest> findByStatusInOrderByIdDesc(Collection<StockRequestStatus> statuses, Pageable pageable);

    @Query("SELECT max(s.id) FROM StockTontineRequest s")
    Long findMaxId();

    @Query("SELECT DISTINCT s FROM StockTontineRequest s "
            + "LEFT JOIN FETCH s.items i "
            + "LEFT JOIN FETCH i.article "
            + "WHERE s.clientRequestId = :clientRequestId")
    Optional<StockTontineRequest> findByClientRequestIdWithItems(@Param("clientRequestId") String clientRequestId);

    /**
     * Demandes manuelles encore ouvertes d'un commercial, créées depuis {@code since}.
     * Une demande liée à au moins une commande (from-deliveries / manque) est exclue.
     */
    @Query("SELECT DISTINCT s FROM StockTontineRequest s "
            + "LEFT JOIN FETCH s.items i "
            + "LEFT JOIN FETCH i.article "
            + "WHERE s.collector = :collector "
            + "AND s.status IN :statuses "
            + "AND s.createdDate >= :since "
            + "AND NOT EXISTS ("
            + "  SELECT 1 FROM StockTontineRequestDeliveryLink l "
            + "  WHERE l.stockTontineRequest = s "
            + "  AND l.state <> com.optimize.common.entities.enums.State.DELETED"
            + ")")
    List<StockTontineRequest> findRecentManualOpenByCollector(
            @Param("collector") String collector,
            @Param("statuses") Collection<StockRequestStatus> statuses,
            @Param("since") LocalDateTime since);

    @Query("SELECT new com.optimize.elykia.core.dto.StockRequestExportDTO(" +
            "CONCAT(COALESCE(i.itemName, CONCAT(a.type, ': ', a.marque, ' ', a.model, ' ', a.name)), " +
            "CASE WHEN i.saleLine.salePackMode IS NULL " +
            "OR i.saleLine.salePackMode = com.optimize.elykia.core.enumaration.SalePackMode.UNIT " +
            "THEN '' ELSE CONCAT(' (', COALESCE(i.saleLine.packLabel, 'Colis'), ')') END), " +
            "SUM(i.quantity), COALESCE(i.unitPrice, 0.0), " +
            "SUM(CASE WHEN i.saleLine.lineAmount IS NOT NULL THEN i.saleLine.lineAmount " +
            "ELSE (i.quantity * COALESCE(i.unitPrice, 0.0)) END), " +
            "a.type, a.marque, a.model, a.name) " +
            "FROM StockTontineRequest s JOIN s.items i LEFT JOIN i.article a " +
            "WHERE s.status IN :statuses " +
            "AND (:#{#collector == null} = true OR s.collector = :collector) " +
            "AND (:#{#startDate == null} = true OR s.deliveryDate >= :startDate) " +
            "AND (:#{#endDate == null} = true OR s.deliveryDate <= :endDate) " +
            "AND (:#{#requestIds == null || #requestIds.isEmpty()} = true OR s.id IN :requestIds) " +
            "GROUP BY COALESCE(i.itemName, CONCAT(a.type, ': ', a.marque, ' ', a.model, ' ', a.name)), " +
            "i.saleLine.salePackMode, i.saleLine.packLabel, i.unitPrice, " +
            "a.type, a.marque, a.model, a.name " +
            "ORDER BY COALESCE(i.itemName, CONCAT(a.type, ': ', a.marque, ' ', a.model, ' ', a.name))")
    List<com.optimize.elykia.core.dto.StockRequestExportDTO> findAggregatedStockRequests(
            @Param("startDate") java.time.LocalDate startDate,
            @Param("endDate") java.time.LocalDate endDate,
            @Param("collector") String collector,
            @Param("statuses") List<StockRequestStatus> statuses,
            @Param("requestIds") List<Long> requestIds);

    /**
     * Lignes des demandes de sortie pour la fiche PDF : le conditionnement de chaque ligne
     * (colis, taille, prix) est regroupé côté service, une ligne par article et conditionnement.
     */
    @Query("SELECT i FROM StockTontineRequestItem i " +
            "JOIN i.stockTontineRequest s " +
            "LEFT JOIN FETCH i.article a " +
            "WHERE s.status IN :statuses " +
            "AND (:#{#collector == null} = true OR s.collector = :collector) " +
            "AND (:#{#startDate == null} = true OR s.deliveryDate >= :startDate) " +
            "AND (:#{#endDate == null} = true OR s.deliveryDate <= :endDate) " +
            "AND (:#{#requestIds == null || #requestIds.isEmpty()} = true OR s.id IN :requestIds) " +
            "ORDER BY i.id")
    List<com.optimize.elykia.core.entity.stock.StockTontineRequestItem> findExportItems(
            @Param("startDate") java.time.LocalDate startDate,
            @Param("endDate") java.time.LocalDate endDate,
            @Param("collector") String collector,
            @Param("statuses") List<StockRequestStatus> statuses,
            @Param("requestIds") List<Long> requestIds);

    @Query("SELECT new com.optimize.elykia.core.dto.stock.StockTontineRequestListDto(" +
            "s.id, s.reference, s.collector, s.requestDate, s.validationDate, s.deliveryDate, s.status) " +
            "FROM StockTontineRequest s WHERE " +
            "(:#{#collector == null} = true OR s.collector = :collector) " +
            "AND s.status IN :statuses " +
            "AND (:#{#startDate == null} = true OR COALESCE(s.deliveryDate, s.requestDate) >= :startDate) " +
            "AND (:#{#endDate == null} = true OR COALESCE(s.deliveryDate, s.requestDate) <= :endDate) " +
            "ORDER BY s.id DESC")
    Page<com.optimize.elykia.core.dto.stock.StockTontineRequestListDto> findFilteredList(
            @Param("collector") String collector,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("statuses") Collection<StockRequestStatus> statuses,
            Pageable pageable);

    @Query("SELECT DISTINCT s FROM StockTontineRequest s " +
            "LEFT JOIN FETCH s.items i " +
            "LEFT JOIN FETCH i.article " +
            "WHERE s.id = :id")
    Optional<StockTontineRequest> findByIdWithItems(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM StockTontineRequest s WHERE s.id = :id")
    Optional<StockTontineRequest> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT s FROM StockTontineRequest s WHERE " +
            "(:#{#collector == null} = true OR s.collector = :collector) " +
            "AND s.status IN :statuses " +
            "AND (:#{#startDate == null} = true OR COALESCE(s.deliveryDate, s.requestDate) >= :startDate) " +
            "AND (:#{#endDate == null} = true OR COALESCE(s.deliveryDate, s.requestDate) <= :endDate) " +
            "ORDER BY s.id DESC")
    Page<StockTontineRequest> findFiltered(
            @Param("collector") String collector,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("statuses") Collection<StockRequestStatus> statuses,
            Pageable pageable);

    @Query("SELECT s.status, COUNT(s) FROM StockTontineRequest s WHERE " +
            "(:#{#collector == null} = true OR s.collector = :collector) " +
            "AND s.status IN :statuses " +
            "AND (:#{#startDate == null} = true OR COALESCE(s.deliveryDate, s.requestDate) >= :startDate) " +
            "AND (:#{#endDate == null} = true OR COALESCE(s.deliveryDate, s.requestDate) <= :endDate) " +
            "GROUP BY s.status")
    List<Object[]> countByStatusFiltered(
            @Param("collector") String collector,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("statuses") Collection<StockRequestStatus> statuses);
}
