package com.optimize.elykia.tontine.infrastructure.persistence;

import com.optimize.common.entities.repository.GenericRepository;
import com.optimize.elykia.tontine.domain.StockTontineRequestItemSource;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface StockTontineRequestItemSourceRepository
        extends GenericRepository<StockTontineRequestItemSource, Long> {

    /** Parts de demande de stock qui citent une ligne de la commande. */
    @Query("""
            SELECT s FROM StockTontineRequestItemSource s
            JOIN FETCH s.requestItem ri
            WHERE s.deliveryItem.delivery.id = :deliveryId
            """)
    List<StockTontineRequestItemSource> findByDeliveryId(@Param("deliveryId") Long deliveryId);
}
