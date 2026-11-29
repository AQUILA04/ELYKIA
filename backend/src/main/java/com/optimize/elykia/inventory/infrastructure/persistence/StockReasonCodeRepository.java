package com.optimize.elykia.inventory.infrastructure.persistence;

import com.optimize.elykia.inventory.domain.StockReasonCode;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface StockReasonCodeRepository extends JpaRepository<StockReasonCode, Long> {

    Optional<StockReasonCode> findByCode(String code);

    List<StockReasonCode> findByActiveTrueOrderByLabelAsc();

    List<StockReasonCode> findAllByOrderByLabelAsc();
}
