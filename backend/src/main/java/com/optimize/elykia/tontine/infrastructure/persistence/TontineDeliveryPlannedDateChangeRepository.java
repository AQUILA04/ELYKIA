package com.optimize.elykia.tontine.infrastructure.persistence;

import com.optimize.elykia.tontine.domain.TontineDeliveryPlannedDateChange;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TontineDeliveryPlannedDateChangeRepository
        extends JpaRepository<TontineDeliveryPlannedDateChange, Long> {
}
