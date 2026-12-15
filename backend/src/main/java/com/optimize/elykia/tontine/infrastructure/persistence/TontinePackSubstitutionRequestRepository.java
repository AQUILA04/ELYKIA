package com.optimize.elykia.tontine.infrastructure.persistence;

import com.optimize.elykia.tontine.domain.TontinePackSubstitutionRequest;
import com.optimize.elykia.tontine.domain.TontinePackSubstitutionStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TontinePackSubstitutionRequestRepository extends JpaRepository<TontinePackSubstitutionRequest, Long> {
    List<TontinePackSubstitutionRequest> findByDeliveryIdOrderByCreatedAtDesc(Long deliveryId);

    List<TontinePackSubstitutionRequest> findByStatusOrderByCreatedAtDesc(TontinePackSubstitutionStatus status);
}
