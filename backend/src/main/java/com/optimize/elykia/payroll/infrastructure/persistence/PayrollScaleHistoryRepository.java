package com.optimize.elykia.payroll.infrastructure.persistence;

import com.optimize.elykia.payroll.domain.PayrollScaleHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PayrollScaleHistoryRepository extends JpaRepository<PayrollScaleHistory, Long> {
    List<PayrollScaleHistory> findByScaleIdOrderByOccurredAtDesc(Long scaleId);
}
