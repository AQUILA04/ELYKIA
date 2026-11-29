package com.optimize.elykia.inventory.infrastructure.persistence;

import com.optimize.elykia.inventory.domain.StockSettings;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface StockSettingsRepository extends JpaRepository<StockSettings, Long> {

    Optional<StockSettings> findByAgencyId(Long agencyId);

    Optional<StockSettings> findByAgencyIdIsNull();
}
