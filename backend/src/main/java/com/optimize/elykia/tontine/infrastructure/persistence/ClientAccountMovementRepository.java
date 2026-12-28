package com.optimize.elykia.tontine.infrastructure.persistence;

import com.optimize.common.entities.repository.GenericRepository;
import com.optimize.elykia.tontine.domain.ClientAccountMovement;

public interface ClientAccountMovementRepository extends GenericRepository<ClientAccountMovement, Long> {
    java.util.Optional<ClientAccountMovement> findByTontineDelivery_Id(Long deliveryId);
}
