package com.optimize.elykia.tontine.infrastructure.persistence;

import com.optimize.common.entities.repository.GenericRepository;
import com.optimize.elykia.tontine.domain.StockTontineRequestDeliveryLink;
import com.optimize.elykia.sale.domain.StockRequestStatus;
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
            LEFT JOIN FETCH d.tontineMember member
            LEFT JOIN FETCH member.client
            WHERE l.stockTontineRequest.id IN :stockRequestIds
              AND l.state <> 'DELETED'
            """)
    List<StockTontineRequestDeliveryLink> findByStockRequestIds(
            @Param("stockRequestIds") Collection<Long> stockRequestIds);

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
            SELECT DISTINCT l.delivery.id FROM StockTontineRequestDeliveryLink l
            WHERE l.delivery.id IN :deliveryIds
              AND l.state <> 'DELETED'
              AND l.stockTontineRequest.status IN :activeStatuses
            """)
    List<Long> findActiveDeliveryIds(
            @Param("deliveryIds") Collection<Long> deliveryIds,
            @Param("activeStatuses") Collection<StockRequestStatus> activeStatuses);
}
