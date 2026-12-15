package com.optimize.elykia.core.repository;

import com.optimize.common.entities.repository.GenericRepository;
import com.optimize.elykia.core.entity.stock.StockTontineRequestDeliveryLink;
import com.optimize.elykia.core.enumaration.StockRequestStatus;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface StockTontineRequestDeliveryLinkRepository
        extends GenericRepository<StockTontineRequestDeliveryLink, Long> {

    @Query("""
            SELECT l FROM StockTontineRequestDeliveryLink l
            JOIN FETCH l.stockTontineRequest sr
            JOIN FETCH l.delivery d
            JOIN FETCH d.tontineMember
            WHERE l.stockTontineRequest.id = :stockRequestId
              AND l.state <> 'DELETED'
            """)
    List<StockTontineRequestDeliveryLink> findByStockRequestId(@Param("stockRequestId") Long stockRequestId);

    /** Liens de la commande avec toutes les demandes, quel que soit leur statut. */
    @Query("""
            SELECT l FROM StockTontineRequestDeliveryLink l
            JOIN FETCH l.stockTontineRequest sr
            WHERE l.delivery.id = :deliveryId
              AND l.state <> 'DELETED'
            ORDER BY l.id
            """)
    List<StockTontineRequestDeliveryLink> findByDeliveryId(@Param("deliveryId") Long deliveryId);

    @Query("""
            SELECT l FROM StockTontineRequestDeliveryLink l
            JOIN FETCH l.delivery d
            WHERE l.stockTontineRequest.id IN :stockRequestIds
              AND l.state <> 'DELETED'
            """)
    List<StockTontineRequestDeliveryLink> findByStockRequestIds(
            @Param("stockRequestIds") Collection<Long> stockRequestIds);

    @Query("""
            SELECT l.stockTontineRequest.id, COUNT(l.id)
            FROM StockTontineRequestDeliveryLink l
            WHERE l.stockTontineRequest.id IN :stockRequestIds
              AND l.state <> 'DELETED'
            GROUP BY l.stockTontineRequest.id
            """)
    List<Object[]> countByStockRequestIds(@Param("stockRequestIds") Collection<Long> stockRequestIds);

    @Query("""
            SELECT l FROM StockTontineRequestDeliveryLink l
            JOIN FETCH l.delivery d
            JOIN FETCH d.tontineMember m
            JOIN FETCH m.client
            WHERE l.stockTontineRequest.id = :stockRequestId
              AND l.state <> 'DELETED'
            ORDER BY d.reference
            """)
    List<StockTontineRequestDeliveryLink> findLinkedOrders(@Param("stockRequestId") Long stockRequestId);

    @Query("""
            SELECT CASE WHEN COUNT(l) > 0 THEN true ELSE false END
            FROM StockTontineRequestDeliveryLink l
            JOIN l.stockTontineRequest sr
            WHERE l.delivery.id = :deliveryId
              AND l.state <> 'DELETED'
              AND sr.status IN :activeStatuses
            """)
    boolean existsActiveForDelivery(
            @Param("deliveryId") Long deliveryId,
            @Param("activeStatuses") Collection<StockRequestStatus> activeStatuses);

    @Query("""
            SELECT l.delivery.id
            FROM StockTontineRequestDeliveryLink l
            JOIN l.stockTontineRequest sr
            WHERE l.delivery.id IN :deliveryIds
              AND l.state <> 'DELETED'
              AND sr.status IN :activeStatuses
            """)
    List<Long> findActiveDeliveryIds(
            @Param("deliveryIds") Collection<Long> deliveryIds,
            @Param("activeStatuses") Collection<StockRequestStatus> activeStatuses);

    /** Board de pilotage des livraisons : commandes de la session reprises dans une demande de sortie active. */
    @Query("""
            SELECT new com.optimize.elykia.core.service.tontine.board.BoardLinkRow(
                d.id, sr.id, sr.reference, sr.status, sr.collector, sr.requestDate, sr.deliveryDate
            )
            FROM StockTontineRequestDeliveryLink l
            JOIN l.stockTontineRequest sr
            JOIN l.delivery d
            JOIN d.tontineMember tm
            JOIN tm.tontineSession s
            WHERE s.year = :year
              AND l.state <> 'DELETED'
              AND sr.status NOT IN (
                  com.optimize.elykia.core.enumaration.StockRequestStatus.CANCELLED,
                  com.optimize.elykia.core.enumaration.StockRequestStatus.REFUSED
              )
            """)
    List<com.optimize.elykia.core.service.tontine.board.BoardLinkRow> findBoardLinkRows(@Param("year") Integer year);
}
